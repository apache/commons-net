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
package org.apache.commons.net.ftp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketAddress;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.commons.io.function.IOConsumer;
import org.apache.commons.net.DefaultSocketFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FTPSClientDataConnectionTest {

    private static final InetAddress LOOPBACK = InetAddress.getLoopbackAddress();

    private static final class LocalDataSocket extends Socket {

        private final IOException closeFailure;

        LocalDataSocket(final IOException closeFailure) {
            this.closeFailure = closeFailure;
        }

        @Override
        public void close() throws IOException {
            if (!isClosed()) {
                super.close();
                if (closeFailure != null) {
                    throw closeFailure;
                }
            }
        }

        @Override
        public void connect(final SocketAddress address, final int timeout) {
            // No network I/O.
        }

        @Override
        public InetAddress getInetAddress() {
            return LOOPBACK;
        }
    }

    private static FTPSClient newClient(final Socket dataSocket, final IOConsumer<Socket> prepare) {
        final FTPSClient client = new FTPSClient() {
            @Override
            protected void _prepareDataSocket_(final Socket socket) throws IOException {
                prepare.accept(socket);
            }

            @Override
            public int epsv() {
                _replyLines.clear();
                _replyLines.add("229 Entering Extended Passive Mode (|||2121|)");
                return FTPReply.ENTERING_EPSV_MODE;
            }

            @Override
            public InetAddress getRemoteAddress() {
                return LOOPBACK;
            }

            @Override
            public int sendCommand(final String command, final String argument) {
                return FTPReply.FILE_STATUS_OK;
            }
        };
        client.enterLocalPassiveMode();
        client.setUseEPSVwithIPv4(true);
        client.setSocketFactory(new DefaultSocketFactory() {
            @Override
            public Socket createSocket() {
                return dataSocket;
            }
        });
        return client;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void testClosesDataSocketWhenPreparationFails(final boolean failWithRuntimeException) throws IOException {
        final IOException closeFailure = new IOException("Could not close the data socket");
        final IOException checkedFailure = new IOException("Could not prepare the data socket");
        final IllegalStateException uncheckedFailure = new IllegalStateException("Could not prepare the data socket");
        try (Socket dataSocket = new LocalDataSocket(closeFailure)) {
            final FTPSClient client = newClient(dataSocket, socket -> {
                assertSame(dataSocket, socket);
                if (failWithRuntimeException) {
                    throw uncheckedFailure;
                }
                throw checkedFailure;
            });

            final Exception thrown = assertThrows(Exception.class, () -> client._openDataConnection_("LIST", null));
            assertSame(failWithRuntimeException ? uncheckedFailure : checkedFailure, thrown);
            assertTrue(dataSocket.isClosed());
            assertEquals(1, thrown.getSuppressed().length);
            assertSame(closeFailure, thrown.getSuppressed()[0]);
        }
    }

    @Test
    void testReturnsThePreparedSocketOpen() throws IOException {
        try (Socket dataSocket = new LocalDataSocket(null)) {
            final AtomicReference<Socket> prepared = new AtomicReference<>();
            final FTPSClient client = newClient(dataSocket, prepared::set);

            assertSame(dataSocket, client._openDataConnection_("LIST", null));
            assertSame(dataSocket, prepared.get());
            assertFalse(dataSocket.isClosed());
        }
    }
}
