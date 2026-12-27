/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *   https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.apache.commons.net.ftp;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Iterator;

import org.apache.commons.net.DefaultSocketFactory;
import org.junit.jupiter.api.Test;

/**
 * Tests ownership of the data socket while setting up an HTTP tunnel.
 */
class FTPHTTPClientDataConnectionTest {

    private static final String OK = "HTTP/1.1 200 OK\r\n\r\n";
    private static final String CONTROL = OK + "220 Ready\r\n229 Entering Extended Passive Mode (|||1234|)\r\n";

    private static FTPHTTPClient connect(final Socket control, final Socket data) throws IOException {
        final FTPHTTPClient client = new FTPHTTPClient("proxy.example", 8080);
        final Iterator<Socket> sockets = Arrays.asList(control, data).iterator();
        client.setSocketFactory(new DefaultSocketFactory() {
            @Override
            public Socket createSocket(final String host, final int port) {
                return sockets.next();
            }
        });
        client.connect("ftp.example", 21);
        client.enterLocalPassiveMode();
        client.setUseEPSVwithIPv4(true);
        return client;
    }

    private static Socket socket(final String replies) {
        return new Socket() {
            private final InputStream input = new ByteArrayInputStream(replies.getBytes(StandardCharsets.US_ASCII));

            @Override
            public InetAddress getInetAddress() {
                return InetAddress.getLoopbackAddress();
            }

            @Override
            public InputStream getInputStream() {
                return input;
            }

            @Override
            public OutputStream getOutputStream() {
                return new ByteArrayOutputStream();
            }
        };
    }

    @Test
    void testClosesDataSocketWhenCommandReplyIsMissing() throws IOException {
        try (Socket control = socket(CONTROL); Socket data = socket(OK)) {
            final FTPHTTPClient client = connect(control, data);
            assertThrows(FTPConnectionClosedException.class, () -> client._openDataConnection_(FTPCmd.LIST, null));
            assertTrue(data.isClosed());
        }
    }

    @Test
    void testClosesDataSocketWhenFtpRejectsTransfer() throws IOException {
        try (Socket control = socket(CONTROL + "550 Not available\r\n"); Socket data = socket(OK)) {
            final FTPHTTPClient client = connect(control, data);
            assertNull(client._openDataConnection_(FTPCmd.LIST, null));
            assertTrue(data.isClosed());
        }
    }

    @Test
    void testClosesDataSocketWhenProxyRejectsTunnel() throws IOException {
        try (Socket control = socket(CONTROL); Socket data = socket("HTTP/1.1 403 Forbidden\r\n\r\n")) {
            final FTPHTTPClient client = connect(control, data);
            final IOException error = assertThrows(IOException.class, () -> client._openDataConnection_(FTPCmd.LIST, null));
            assertTrue(error.getMessage().contains("403 Forbidden"));
            assertTrue(data.isClosed());
            assertFalse(control.isClosed());
        }
    }

    @Test
    void testReturnsOpenDataSocketWhenTunnelSucceeds() throws IOException {
        try (Socket control = socket(CONTROL + "150 Opening data connection\r\n"); Socket data = socket(OK)) {
            final FTPHTTPClient client = connect(control, data);
            assertSame(data, client._openDataConnection_(FTPCmd.LIST, null));
            assertFalse(data.isClosed());
        }
    }
}
