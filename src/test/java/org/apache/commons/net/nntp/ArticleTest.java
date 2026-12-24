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

package org.apache.commons.net.nntp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/**
 * Tests {@link Article}.
 */
class ArticleTest {

    @Test
    void testPrintThreadWritesChildrenAndSiblingsToGivenPrintStream() throws UnsupportedEncodingException {
        final Article root = new Article();
        root.setSubject("Root");
        root.setFrom("root@example.com");
        root.setArticleId("<root@example.com>");

        final Article child = new Article();
        child.setSubject("Child");
        child.setFrom("child@example.com");
        child.setArticleId("<child@example.com>");

        final Article sibling = new Article();
        sibling.setSubject("Sibling");
        sibling.setFrom("sibling@example.com");
        sibling.setArticleId("<sibling@example.com>");

        root.setChild(child);
        root.setNext(sibling);

        final String utf8 = StandardCharsets.UTF_8.name();
        final ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (PrintStream ps = new PrintStream(baos, true, utf8)) {
            Article.printThread(root, ps);
        }

        final String sep = System.lineSeparator();
        final String expected = "Root\troot@example.com\t<root@example.com>" + sep
                + "==>Child\tchild@example.com\t<child@example.com>" + sep
                + "Sibling\tsibling@example.com\t<sibling@example.com>" + sep;
        assertEquals(expected, baos.toString(utf8));
    }
}
