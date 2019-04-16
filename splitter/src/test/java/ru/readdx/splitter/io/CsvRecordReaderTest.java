package ru.readdx.splitter.io;

import org.junit.Test;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class CsvRecordReaderTest {

    private static List<List<String>> readAll(String text, char delimiter, char quote, char escape)
            throws IOException {
        CsvRecordReader reader = new CsvRecordReader(new StringReader(text), delimiter, quote, escape);
        List<List<String>> result = new ArrayList<List<String>>();
        List<String> record;
        while ((record = reader.readRecord()) != null) {
            result.add(record);
        }
        return result;
    }

    @Test
    public void readsSimpleRecords() throws IOException {
        List<List<String>> records = readAll("a,b,c\n1,2,3\n", ',', '"', '"');
        assertEquals(2, records.size());
        assertEquals(Arrays.asList("a", "b", "c"), records.get(0));
        assertEquals(Arrays.asList("1", "2", "3"), records.get(1));
    }

    @Test
    public void handlesQuotedFieldsWithDelimitersAndNewlines() throws IOException {
        List<List<String>> records = readAll("id,text\r\n1,\"hello, \"\"world\"\"\nnext line\"\r\n2,x", ',', '"', '"');
        assertEquals(3, records.size());
        assertEquals("hello, \"world\"\nnext line", records.get(1).get(1));
        assertEquals(Arrays.asList("2", "x"), records.get(2));
    }

    @Test
    public void handlesBackslashEscaping() throws IOException {
        List<List<String>> records = readAll("1;\"say \\\"hi\\\"\";3\n", ';', '"', '\\');
        assertEquals(Arrays.asList("1", "say \"hi\"", "3"), records.get(0));
    }

    @Test
    public void keepsEmptyFieldsAndSkipsBlankLines() throws IOException {
        List<List<String>> records = readAll("a,,c\n\n\n,,\n", ',', '"', '"');
        assertEquals(2, records.size());
        assertEquals(Arrays.asList("a", "", "c"), records.get(0));
        assertEquals(Arrays.asList("", "", ""), records.get(1));
    }

    @Test
    public void countsUnterminatedQuote() throws IOException {
        CsvRecordReader reader = new CsvRecordReader(new StringReader("1,\"open\n2,3"), ',', '"', '"');
        List<String> record = reader.readRecord();
        assertEquals(Arrays.asList("1", "open\n2,3"), record);
        assertNull(reader.readRecord());
        assertEquals(1L, reader.getUnterminatedQuoteCount());
    }

    @Test
    public void writerOutputIsReadBack() throws IOException {
        List<String> original = Arrays.asList("plain", "with,comma", "with \"quote\"", "multi\nline", " padded ", "");
        StringWriter out = new StringWriter();
        CsvRecordWriter writer = new CsvRecordWriter(out);
        writer.writeRecord(original);
        writer.writeRecord(Arrays.asList(""));
        writer.flush();

        List<List<String>> records = readAll(out.toString(), ',', '"', '"');
        assertEquals(2, records.size());
        assertEquals(original, records.get(0));
        assertEquals(Arrays.asList(""), records.get(1));
    }
}
