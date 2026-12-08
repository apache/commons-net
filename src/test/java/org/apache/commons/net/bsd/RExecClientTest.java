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

package org.apache.commons.net.bsd;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Tests {@link RExecClient}.
 */
class RExecClientTest {

    private static final class DisconnectClient extends RExecClient {
        private boolean socketClosed;

        DisconnectClient(final InputStream errorStream, final Error socketFailure) {
            _errorStream_ = errorStream;
            _socket_ = new Socket() {
                @Override
                public synchronized void close() {
                    socketClosed = true;
                    if (socketFailure != null) {
                        throw socketFailure;
                    }
                }
            };
        }
    }

    private RExecClient newClient() {
        return new RExecClient();
    }

    @Test
    void testConstructor() {
        assertDoesNotThrow(RExecClient::new);
    }

    @Test
    void testDefaultPort() {
        assertEquals(RExecClient.DEFAULT_PORT, newClient().getDefaultPort());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void testDisconnectClosesPrimaryAfterErrorStreamFails(final boolean failPrimary) {
        final IOException errorStreamFailure = new IOException("secondary stream");
        final Error socketFailure = failPrimary ? new AssertionError("primary socket") : null;
        final InputStream errorStream = new ByteArrayInputStream(new byte[0]) {
            @Override
            public void close() throws IOException {
                throw errorStreamFailure;
            }
        };
        final DisconnectClient client = new DisconnectClient(errorStream, socketFailure);
        final IOException failure = assertThrows(IOException.class, client::disconnect);
        assertSame(errorStreamFailure, failure);
        assertTrue(client.socketClosed);
        assertNull(client.getErrorStream());
        assertArrayEquals(failPrimary ? new Throwable[] { socketFailure } : new Throwable[0], failure.getSuppressed());
    }

    @Test
    void testGetErrorStream() throws IOException {
        try (InputStream inputStream = newClient().getErrorStream()) {
            assertNull(inputStream);
        }
    }

    @Test
    void testGetInputStream() throws IOException {
        try (InputStream inputStream = newClient().getInputStream()) {
            assertNull(inputStream);
        }
    }

    @Test
    void testGetOutputStream() throws IOException {
        try (OutputStream outputStream = newClient().getOutputStream()) {
            assertNull(outputStream);
        }
    }

}
