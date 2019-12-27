package ru.readdx.splitter.dialect;

import org.apache.commons.io.FileUtils;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ru.readdx.splitter.SplitterException;
import ru.readdx.splitter.config.SplitterConfig;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HeuristicDialectDetectorTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private final DialectDetector detector = new HeuristicDialectDetector();

    private CsvDialect detect(String content, String charset) throws IOException, SplitterException {
        File file = folder.newFile();
        FileUtils.writeByteArrayToFile(file, content.getBytes(Charset.forName(charset)));
        return detector.detect(SplitterConfig.builder().inputFile(file).detectOnly(true).build());
    }

    @Test
    public void detectsCommaSeparatedWithHeader() throws Exception {
        CsvDialect dialect = detect("id,name,price\n1,apple,1.5\n2,pear,2.25\n3,plum,0.5\n", "UTF-8");
        assertEquals("UTF-8", dialect.getEncoding());
        assertEquals(',', dialect.getDelimiter());
        assertEquals('"', dialect.getQuoteChar());
        assertTrue(dialect.isDoubleQuoteEscaping());
        assertTrue(dialect.isHasHeader());
    }

    @Test
    public void detectsSemicolonWithDecimalComma() throws Exception {
        CsvDialect dialect = detect("код;сумма;дата\n1;10,5;01.02.2019\n2;3,25;02.02.2019\n3;7,0;03.02.2019\n",
                "windows-1251");
        assertEquals("windows-1251", dialect.getEncoding());
        assertEquals(';', dialect.getDelimiter());
        assertTrue(dialect.isHasHeader());
    }

    @Test
    public void detectsTabWithoutHeader() throws Exception {
        CsvDialect dialect = detect("1\t2.5\t3\n4\t5.5\t6\n7\t8.5\t9\n", "UTF-8");
        assertEquals('\t', dialect.getDelimiter());
        assertFalse(dialect.isHasHeader());
    }

    @Test
    public void detectsTextHeaderOverTextData() throws Exception {
        CsvDialect dialect = detect("name,city\nIvan,Moscow\nAnna,Kazan\nPetr,Omsk\n", "UTF-8");
        assertTrue(dialect.isHasHeader());
    }

    @Test
    public void detectsUtf8BomAndBackslashEscape() throws Exception {
        CsvDialect dialect = detect("﻿a|b\n1|\"x \\\"y\\\"\"\n2|z\n", "UTF-8");
        assertEquals(3, dialect.getBomLength());
        assertEquals('|', dialect.getDelimiter());
        assertEquals('\\', dialect.getEscapeChar());
    }

    @Test
    public void explicitOptionsOverrideHeuristics() throws Exception {
        File file = folder.newFile();
        FileUtils.writeStringToFile(file, "a,b\n1,2\n", "UTF-8");
        CsvDialect dialect = detector.detect(SplitterConfig.builder()
                .inputFile(file)
                .detectOnly(true)
                .delimiter(';')
                .hasHeader(Boolean.FALSE)
                .encoding("ISO-8859-1")
                .build());
        assertEquals(';', dialect.getDelimiter());
        assertFalse(dialect.isHasHeader());
        assertEquals("ISO-8859-1", dialect.getEncoding());
    }

    @Test
    public void utf8TailTrimming() {
        byte[] bytes = "abЖ".getBytes(Charset.forName("UTF-8"));
        // обрезаем последний байт двухбайтового символа «Ж»
        assertEquals(2, EncodingDetector.trimIncompleteUtf8Tail(bytes, bytes.length - 1));
        assertEquals(bytes.length, EncodingDetector.trimIncompleteUtf8Tail(bytes, bytes.length));
    }
}
