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

package org.apache.commons.net.tftp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

/**
 * Tests that {@link TFTPClient} only transfers with the host the request was sent to.
 */
class TFTPClientSourceAddressTest {

    private static final int BUFFER_SIZE = TFTPPacket.SEGMENT_SIZE + 4;

    private static final byte[] PAYLOAD = "payload".getBytes(StandardCharsets.US_ASCII);

    /**
     * Finds a local address other than the loopback address, so that a datagram sent from it reaches the client with a source address the client never
     * addressed.
     *
     * @return another local address, or null when this host only has a loopback address.
     */
    private static InetAddress findNonLoopbackAddress() throws IOException {
        for (final NetworkInterface networkInterface : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!networkInterface.isUp() || networkInterface.isLoopback()) {
                continue;
            }
            for (final InetAddress address : Collections.list(networkInterface.getInetAddresses())) {
                if (address instanceof Inet4Address && !address.isLoopbackAddress() && !address.isLinkLocalAddress()) {
                    return address;
                }
            }
        }
        return null;
    }

    private static TFTPClient newClient() throws IOException {
        final TFTPClient client = new TFTPClient();
        client.setDefaultTimeout(Duration.ofSeconds(1));
        client.setMaxTimeouts(3);
        client.open();
        return client;
    }

    @Test
    void testReceiveFileIgnoresDataFromAnotherHost() throws Exception {
        final InetAddress other = findNonLoopbackAddress();
        assumeTrue(other != null, "needs a local address besides the loopback address");
        final InetAddress server = InetAddress.getLoopbackAddress();
        final ExecutorService executor = Executors.newSingleThreadExecutor();
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        // The server socket never answers; it is here to receive the read request and to keep the port reachable.
        try (DatagramSocket serverSocket = new DatagramSocket(new InetSocketAddress(server, 0));
                DatagramSocket otherSocket = new DatagramSocket(new InetSocketAddress(other, 0));
                TFTPClient client = newClient()) {
            final int clientPort = client.getLocalPort();
            final Future<Integer> transfer = executor
                    .submit(() -> client.receiveFile("file.txt", TFTP.OCTET_MODE, output, server, serverSocket.getLocalPort()));
            serverSocket.setSoTimeout(30_000);
            serverSocket.receive(new DatagramPacket(new byte[BUFFER_SIZE], BUFFER_SIZE));
            // Answer the read request from an address the client never addressed.
            otherSocket.send(new TFTPDataPacket(other, clientPort, 1, PAYLOAD, 0, PAYLOAD.length).newDatagram());
            assertInstanceOf(IOException.class, assertThrows(ExecutionException.class, transfer::get).getCause());
            assertEquals(0, output.size());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void testSendFileIgnoresAcknowledgementFromAnotherHost() throws Exception {
        final InetAddress other = findNonLoopbackAddress();
        assumeTrue(other != null, "needs a local address besides the loopback address");
        final InetAddress server = InetAddress.getLoopbackAddress();
        final ExecutorService executor = Executors.newSingleThreadExecutor();
        // The server socket never answers; it is here to receive the write request and to keep the port reachable.
        try (DatagramSocket serverSocket = new DatagramSocket(new InetSocketAddress(server, 0));
                DatagramSocket otherSocket = new DatagramSocket(new InetSocketAddress(other, 0));
                TFTPClient client = newClient()) {
            final int clientPort = client.getLocalPort();
            final Future<?> transfer = executor.submit(() -> {
                client.sendFile("file.txt", TFTP.OCTET_MODE, new ByteArrayInputStream(PAYLOAD), server, serverSocket.getLocalPort());
                return null;
            });
            serverSocket.setSoTimeout(30_000);
            serverSocket.receive(new DatagramPacket(new byte[BUFFER_SIZE], BUFFER_SIZE));
            // Acknowledge the write request from an address the client never addressed.
            otherSocket.send(new TFTPAckPacket(other, clientPort, 0).newDatagram());
            final DatagramPacket answer = new DatagramPacket(new byte[BUFFER_SIZE], BUFFER_SIZE);
            otherSocket.setSoTimeout(30_000);
            otherSocket.receive(answer);
            // An error, not the file.
            assertEquals(TFTPPacket.ERROR, answer.getData()[1]);
            assertInstanceOf(IOException.class, assertThrows(ExecutionException.class, transfer::get).getCause());
        } finally {
            executor.shutdownNow();
        }
    }
}
