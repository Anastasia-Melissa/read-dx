package ru.readdx.splitter.split;

import org.apache.commons.io.FileUtils;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ru.readdx.splitter.config.SplitterConfig;
import ru.readdx.splitter.dialect.CsvDialect;
import ru.readdx.splitter.dialect.HeuristicDialectDetector;
import ru.readdx.splitter.io.CsvRecordReader;
import ru.readdx.splitter.manifest.ChunkDescriptor;
import ru.readdx.splitter.manifest.SplitManifest;

import java.io.File;
import java.io.InputStreamReader;
import java.io.FileInputStream;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CsvFileSplitterTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void splitsOnRecordBoundariesAndPreservesAllRows() throws Exception {
        StringBuilder content = new StringBuilder("id;comment;value\n");
        int rows = 5000;
        for (int i = 0; i < rows; i++) {
            content.append(i).append(";\"строка ").append(i).append("\nпродолжение; \"\"цитата\"\"\";")
                    .append(i * 1.5).append('\n');
        }
        File input = folder.newFile("input.csv");
        FileUtils.writeStringToFile(input, content.toString(), "UTF-8");
        File output = new File(folder.getRoot(), "out");

        SplitterConfig config = SplitterConfig.builder()
                .inputFile(input)
                .outputDirectory(output)
                .chunkSizeBytes(32 * 1024)
                .build();
        CsvDialect dialect = new HeuristicDialectDetector().detect(config);
        SplitManifest manifest = new CsvFileSplitter().split(config, dialect);

        assertEquals(Arrays.asList("id", "comment", "value"), manifest.getColumns());
        assertEquals(rows, manifest.getTotalRows());
        assertEquals(0L, manifest.getIrregularRows());
        assertTrue("ожидается несколько фрагментов", manifest.getChunks().size() > 3);

        long expectedFirstRow = 0;
        long readRows = 0;
        for (ChunkDescriptor chunk : manifest.getChunks()) {
            assertEquals(expectedFirstRow, chunk.getFirstRow());
            CsvRecordReader reader = new CsvRecordReader(
                    new InputStreamReader(new FileInputStream(new File(output, chunk.getFile())), "UTF-8"),
                    ',', '"', '"');
            try {
                assertEquals(manifest.getColumns(), reader.readRecord());
                List<String> record;
                while ((record = reader.readRecord()) != null) {
                    assertEquals(3, record.size());
                    assertEquals(String.valueOf(readRows), record.get(0));
                    assertEquals("строка " + readRows + "\nпродолжение; \"цитата\"", record.get(1));
                    readRows++;
                }
            } finally {
                reader.close();
            }
            expectedFirstRow += chunk.getRowCount();
        }
        assertEquals(rows, readRows);
    }

    @Test
    public void generatesColumnNamesAndCountsIrregularRows() throws Exception {
        File input = folder.newFile("noheader.csv");
        FileUtils.writeStringToFile(input, "1,2,3\n4,5\n6,7,8,9\n", "UTF-8");
        File output = new File(folder.getRoot(), "out2");
        SplitterConfig config = SplitterConfig.builder()
                .inputFile(input)
                .outputDirectory(output)
                .hasHeader(Boolean.FALSE)
                .build();
        CsvDialect dialect = new HeuristicDialectDetector().detect(config);
        SplitManifest manifest = new CsvFileSplitter().split(config, dialect);

        assertEquals(Arrays.asList("column_1", "column_2", "column_3"), manifest.getColumns());
        assertEquals(3L, manifest.getTotalRows());
        assertEquals(2L, manifest.getIrregularRows());
        assertEquals(1, manifest.getChunks().size());
    }
}
