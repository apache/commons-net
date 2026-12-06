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

package org.apache.commons.net;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;

import org.junit.jupiter.api.Test;

/**
 * Tests {@link PrintCommandListener}.
 */
class PrintCommandListenerTest {

    /** Base64 of "\0user\0secret", as sent for AUTH PLAIN. */
    private static final String PLAIN_RESPONSE = "AHVzZXIAc2VjcmV0";
    /** Base64 of "user", as sent for AUTH LOGIN. */
    private static final String LOGIN_USER = "dXNlcg==";
    /** Base64 of "secret", as sent for AUTH LOGIN. */
    private static final String LOGIN_PASSWORD = "c2VjcmV0";

    private final StringWriter out = new StringWriter();
    private final PrintCommandListener listener = new PrintCommandListener(new PrintWriter(out), true);

    private void reply(final int code, final String line) {
        listener.protocolReplyReceived(new ProtocolCommandEvent(this, code, line + "\r\n"));
    }

    private void send(final String command, final String line) {
        listener.protocolCommandSent(new ProtocolCommandEvent(this, command, line + "\r\n"));
    }

    @Test
    void testImapAuthenticatePlainIsHidden() {
        send("AUTHENTICATE", "AAAB AUTHENTICATE PLAIN");
        reply(3, "+");
        send(PLAIN_RESPONSE, PLAIN_RESPONSE);
        reply(0, "AAAB OK Success");
        send("NOOP", "AAAC NOOP");
        final String log = out.toString();
        assertTrue(log.contains("AAAB AUTHENTICATE PLAIN"));
        assertFalse(log.contains(PLAIN_RESPONSE), log);
        assertTrue(log.contains("AAAC NOOP"));
    }

    @Test
    void testPop3AuthPlainIsHidden() {
        send("AUTH", "AUTH PLAIN");
        reply(2, "+ ");
        send(PLAIN_RESPONSE, PLAIN_RESPONSE);
        reply(0, "+OK Logged in.");
        send("STAT", "STAT");
        final String log = out.toString();
        assertTrue(log.contains("AUTH PLAIN"));
        assertFalse(log.contains(PLAIN_RESPONSE), log);
        assertTrue(log.contains("STAT"));
    }

    @Test
    void testSmtpAuthLoginIsHidden() {
        send("AUTH", "AUTH LOGIN");
        reply(334, "334 VXNlcm5hbWU6");
        send(LOGIN_USER, LOGIN_USER);
        reply(334, "334 UGFzc3dvcmQ6");
        send(LOGIN_PASSWORD, LOGIN_PASSWORD);
        reply(235, "235 2.7.0 Authentication successful");
        send("NOOP", "NOOP");
        final String log = out.toString();
        assertTrue(log.contains("AUTH LOGIN"));
        assertFalse(log.contains(LOGIN_USER), log);
        assertFalse(log.contains(LOGIN_PASSWORD), log);
        assertTrue(log.contains("NOOP"));
    }

    @Test
    void testSmtpAuthPlainIsHidden() {
        send("AUTH", "AUTH PLAIN");
        reply(334, "334 ");
        send(PLAIN_RESPONSE, PLAIN_RESPONSE);
        reply(235, "235 2.7.0 Authentication successful");
        final String log = out.toString();
        assertTrue(log.contains("AUTH PLAIN"));
        assertFalse(log.contains(PLAIN_RESPONSE), log);
    }

    @Test
    void testSmtpAuthRejectedStopsHiding() {
        send("AUTH", "AUTH LOGIN");
        reply(504, "504 5.5.4 Unrecognized authentication type");
        send("NOOP", "NOOP");
        assertTrue(out.toString().contains("NOOP"));
    }

    @Test
    void testUserAndPassAreHidden() {
        send("USER", "USER user");
        reply(331, "331 Please specify the password.");
        send("PASS", "PASS secret");
        reply(230, "230 Login successful.");
        final String log = out.toString();
        assertFalse(log.contains("secret"), log);
        assertTrue(log.contains("USER *******"));
        assertTrue(log.contains("PASS *******"));
    }

    @Test
    void testWithoutSuppressLoginNothingIsHidden() {
        final StringWriter all = new StringWriter();
        final PrintCommandListener verbose = new PrintCommandListener(new PrintWriter(all));
        verbose.protocolCommandSent(new ProtocolCommandEvent(this, "AUTH", "AUTH PLAIN\r\n"));
        verbose.protocolReplyReceived(new ProtocolCommandEvent(this, 334, "334 \r\n"));
        verbose.protocolCommandSent(new ProtocolCommandEvent(this, PLAIN_RESPONSE, PLAIN_RESPONSE + "\r\n"));
        assertTrue(all.toString().contains(PLAIN_RESPONSE));
    }
}
