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
package org.apache.commons.net.io;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link FromNetASCIIOutputStream}.
 */
class FromNetASCIIOutputStreamTest {

    @Test
    void testConsecutiveCarriageReturnsAndIdempotentClose() throws IOException {
        Assumptions.assumeTrue(FromNetASCIIInputStream.isConversionRequired());
        final String sep = System.lineSeparator();

        final ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (FromNetASCIIOutputStream out = new FromNetASCIIOutputStream(baos)) {
            out.write("\r\r\n\r\rX\r\r".getBytes(StandardCharsets.US_ASCII));
            out.close();
            out.close();
        }
        assertEquals("\r" + sep + "\r\rX\r\r", baos.toString(StandardCharsets.US_ASCII.name()));
    }
}
