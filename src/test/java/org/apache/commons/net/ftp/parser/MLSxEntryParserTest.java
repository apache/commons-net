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
package org.apache.commons.net.ftp.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPFileEntryParser;
import org.junit.jupiter.api.Test;
import org.junitpioneer.jupiter.DefaultLocale;

/**
 */
class MLSxEntryParserTest extends AbstractFTPParseTest {

    private static final String[] badsamples = { "Type=cdir;Modify=20141022065101;UNIX.mode=0775;/no/space", // no space between facts and name
            "Type=cdir;Modify=20141022065103;UNIX.mode=0775;", // no name or space
            "/no/leading/space", "", // empty
            "Type=cdir;Modify=20141022065102;UNIX.mode=0775; ", // no name
            "Type=dir;Size; missing =size", "Type=dir missing-semicolon", "Type= missing value and semicolon", " ", // no path
            "Modify=2014; Short stamp", "Type=pdir;Modify=20141205180002Z; /trailing chars in Modify",
            "Type=dir;Modify=2014102206510x2.999;UNIX.mode=0775; modify has spurious chars",
            "Type=file;Size=431;UNIX.mode=7; short mode", "Type=file;Size=431;UNIX.mode=77; short mode",
            "Type=file;Size=abc;UNIX.mode=0775; non-numeric size",
            "Type=file;Size=99999999999999999999;UNIX.mode=0775; size overflow", };

    private static final String[] goodsamples = { "Type=cdir;Modify=20141022065102;UNIX.mode=0775; /commons/net",
            "Type=pdir;Modify=20141205180002;UNIX.mode=0775; /commons", "Type=file;Size=431;Modify=20130303210732;UNIX.mode=0664; HEADER.html",
            "Type=file;Size=1880;Modify=20130611172748;UNIX.mode=0664; README.html",
            "Type=file;Size=2364;Modify=20130611170131;UNIX.mode=0664; RELEASE-NOTES.txt", "Type=dir;Modify=20141022065102;UNIX.mode=0775; binaries",
            "Type=dir;Modify=20141022065102.999;UNIX.mode=0775; source", " /no/facts", // no facts
            "Type=; /empty/fact", "Size=; /empty/size", " Type=cdir;Modify=20141022065102;UNIX.mode=0775; /leading/space", // leading space before facts => it's
                                                                                                                           // a file name!
            "  ", // pathname of space
    };

    @Override
    protected String[] getBadListing() {
        return badsamples;
    }

    @Override
    protected String[] getGoodListing() {
        return goodsamples;
    }

    @Override
    protected FTPFileEntryParser getParser() {
        return MLSxEntryParser.getInstance();
    }

    /**
     * Check if FTPFile entry parsing failed; i.e. if entry is null. We override parent check, as a null timestamp is not acceptable for these tests.
     *
     * @param f FTPFile entry - may be null
     * @return null if f is null
     */
    @Override
    protected FTPFile nullFileOrNullDate(final FTPFile f) {
        return f;
    }

    /**
     * The RFC 3659 time stamp is a numeric Gregorian date. Parsing it must not depend on the JVM default locale's calendar, which, for example,
     * a Thai locale is a Buddhist calendar that would read the year 543 years out.
     */
    @Test
    @DefaultLocale(language = "th", country = "TH")
    void testParseGMTdateTimeWithNonGregorianDefaultLocale() {
        final Calendar parsed = MLSxEntryParser.parseGMTdateTime("20100313224553");
        final GregorianCalendar expected = new GregorianCalendar(TimeZone.getTimeZone("GMT"), Locale.ROOT);
        expected.clear();
        expected.set(2010, Calendar.MARCH, 13, 22, 45, 53);
        assertEquals(expected.getTimeInMillis(), parsed.getTimeInMillis());
    }

    @Override
    @Test
    void testDefaultPrecision() {
        testPrecision("Type=dir;Modify=20141022065102;UNIX.mode=0775; source", CalendarUnit.SECOND);
    }

    @Override
    @Test
    void testParseFieldsOnDirectory() throws Exception {
    }

    @Override
    @Test
    void testParseFieldsOnFile() throws Exception {
    }

    @Override
    @Test
    void testRecentPrecision() { // borrow this method to test milliseconds
        testPrecision("Type=dir;Modify=20141022065102.999;UNIX.mode=0775; source", CalendarUnit.MILLISECOND);
    }
}
