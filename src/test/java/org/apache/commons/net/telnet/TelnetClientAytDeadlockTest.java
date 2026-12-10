/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.commons.net.telnet;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

/**
 * Verifies that {@link TelnetClient#sendAYT(Duration)} cannot deadlock with the
 * {@link TelnetInputStream} reader thread.
 */
class TelnetClientAytDeadlockTest {

    private static String formatDeadlock(final ThreadMXBean bean, final long[] ids) {
        final StringBuilder sb = new StringBuilder("JVM monitor deadlock detected:\n");
        final ThreadInfo[] infos = bean.getThreadInfo(ids, true, true);
        for (final ThreadInfo info : infos) {
            if (info != null) {
                sb.append(info.toString());
            }
        }
        return sb.toString();
    }

    @Test
    void testConcurrentSendAYTDoesNotDeadlock() throws Exception {
        final AtomicBoolean stop = new AtomicBoolean(false);
        final ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();

        try (ServerSocket serverSocket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            final Thread serverThread = new Thread(() -> {
                try (Socket accepted = serverSocket.accept();
                        OutputStream out = accepted.getOutputStream()) {
                    final byte[] chunk = new byte[64];
                    for (int i = 0; i < chunk.length; i++) {
                        chunk[i] = (byte) 'X';
                    }
                    while (!stop.get()) {
                        out.write(chunk);
                        out.flush();
                    }
                } catch (final IOException ignored) {
                    // Expected when test stops server/client
                }
            }, "telnet-ayt-repro-server");
            serverThread.setDaemon(true);
            serverThread.start();

            final TelnetClient client = new TelnetClient();
            client.connect(InetAddress.getLoopbackAddress(), serverSocket.getLocalPort());

            // Drain incoming bytes so TelnetInputStream reader thread stays active calling processAYTResponse()
            final Thread drainThread = new Thread(() -> {
                final byte[] buf = new byte[4096];
                try {
                    while (!stop.get() && client.getInputStream().read(buf) != -1) {
                        // discard
                    }
                } catch (final IOException ignored) {
                    // Expected on disconnect
                }
            }, "telnet-ayt-repro-drain");
            drainThread.setDaemon(true);
            drainThread.start();

            final int callers = 3;
            final CountDownLatch done = new CountDownLatch(callers);
            final Thread[] callerThreads = new Thread[callers];
            for (int i = 0; i < callers; i++) {
                callerThreads[i] = new Thread(() -> {
                    try {
                        for (int iter = 0; iter < 500 && !stop.get(); iter++) {
                            client.sendAYT(Duration.ofMillis(1));
                        }
                    } catch (final Exception ignored) {
                        // Expected on teardown
                    } finally {
                        done.countDown();
                    }
                }, "telnet-ayt-caller-" + i);
                callerThreads[i].setDaemon(true);
                callerThreads[i].start();
            }

            long[] deadlocked = null;
            final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (!done.await(20, TimeUnit.MILLISECONDS)) {
                deadlocked = threadBean.findDeadlockedThreads();
                if (deadlocked != null || System.nanoTime() >= deadline) {
                    break;
                }
            }
            stop.set(true);

            try {
                assertNull(deadlocked, () -> formatDeadlock(threadBean, threadBean.findDeadlockedThreads()));
                assertTrue(done.await(2, TimeUnit.SECONDS), "sendAYT caller threads did not complete in time");
            } finally {
                // Only disconnect if not deadlocked (disconnect() would otherwise block on the deadlocked monitor)
                if (deadlocked == null) {
                    try {
                        client.disconnect();
                    } catch (final IOException ignored) {
                        // ignore
                    }
                }
            }
        }
    }

    @Test
    void testInterruptedSendAYTDoesNotLeaveStaleFlagOrDeadlock() throws Exception {
        final AtomicBoolean stop = new AtomicBoolean(false);
        final AtomicBoolean startFlood = new AtomicBoolean(false);
        final ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();

        try (ServerSocket serverSocket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            final Thread serverThread = new Thread(() -> {
                try (Socket accepted = serverSocket.accept();
                        OutputStream out = accepted.getOutputStream()) {
                    final byte[] chunk = new byte[64];
                    for (int i = 0; i < chunk.length; i++) {
                        chunk[i] = (byte) 'Y';
                    }
                    while (!stop.get()) {
                        if (startFlood.get()) {
                            out.write(chunk);
                            out.flush();
                        } else {
                            try {
                                Thread.sleep(5);
                            } catch (final InterruptedException ignored) {
                                break;
                            }
                        }
                    }
                } catch (final IOException ignored) {
                    // Expected on shutdown
                }
            }, "telnet-ayt-interrupt-server");
            serverThread.setDaemon(true);
            serverThread.start();

            final TelnetClient client = new TelnetClient();
            client.connect(InetAddress.getLoopbackAddress(), serverSocket.getLocalPort());

            final Thread drainThread = new Thread(() -> {
                final byte[] buf = new byte[4096];
                try {
                    while (!stop.get() && client.getInputStream().read(buf) != -1) {
                        // discard
                    }
                } catch (final IOException ignored) {
                    // Expected on disconnect
                }
            }, "telnet-ayt-interrupt-drain");
            drainThread.setDaemon(true);
            drainThread.start();

            // Interrupt a single caller thread while blocked in sendAYT(Duration)
            final CountDownLatch interruptedDone = new CountDownLatch(1);
            final AtomicBoolean sawInterrupted = new AtomicBoolean(false);
            final Thread singleCaller = new Thread(() -> {
                try {
                    client.sendAYT(Duration.ofSeconds(10));
                } catch (final InterruptedException e) {
                    sawInterrupted.set(true);
                } catch (final IOException ignored) {
                    // ignore
                } finally {
                    interruptedDone.countDown();
                }
            }, "telnet-ayt-single-caller");
            singleCaller.setDaemon(true);
            singleCaller.start();

            Thread.sleep(50);
            singleCaller.interrupt();
            assertTrue(interruptedDone.await(2, TimeUnit.SECONDS), "Interrupted sendAYT did not exit");
            assertTrue(sawInterrupted.get(), "Expected InterruptedException from sendAYT");

            // Now server starts sending ordinary output while a single caller invokes sendAYT again.
            // Without resetting aytFlag in finally and fixing the lock order, this deadlocks with TelnetInputStream.
            startFlood.set(true);
            final CountDownLatch retryDone = new CountDownLatch(1);
            final Thread retryCaller = new Thread(() -> {
                try {
                    for (int iter = 0; iter < 500 && !stop.get(); iter++) {
                        client.sendAYT(Duration.ofMillis(1));
                    }
                } catch (final Exception ignored) {
                    // Expected on teardown
                } finally {
                    retryDone.countDown();
                }
            }, "telnet-ayt-retry-caller");
            retryCaller.setDaemon(true);
            retryCaller.start();

            long[] deadlocked = null;
            final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (!retryDone.await(20, TimeUnit.MILLISECONDS)) {
                deadlocked = threadBean.findDeadlockedThreads();
                if (deadlocked != null || System.nanoTime() >= deadline) {
                    break;
                }
            }
            stop.set(true);

            try {
                assertNull(deadlocked, () -> formatDeadlock(threadBean, threadBean.findDeadlockedThreads()));
                assertTrue(retryDone.await(2, TimeUnit.SECONDS), "Retry sendAYT caller did not complete in time");
            } finally {
                if (deadlocked == null) {
                    try {
                        client.disconnect();
                    } catch (final IOException ignored) {
                        // ignore
                    }
                }
            }
        }
    }
}
