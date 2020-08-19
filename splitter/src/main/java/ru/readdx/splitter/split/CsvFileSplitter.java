package ru.readdx.splitter.split;

import org.apache.commons.io.IOUtils;
import org.apache.commons.io.output.CountingOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.readdx.splitter.Constants;
import ru.readdx.splitter.SplitterException;
import ru.readdx.splitter.config.SplitterConfig;
import ru.readdx.splitter.dialect.CsvDialect;
import ru.readdx.splitter.io.CsvRecordReader;
import ru.readdx.splitter.io.CsvRecordWriter;
import ru.readdx.splitter.manifest.ChunkDescriptor;
import ru.readdx.splitter.manifest.DialectDescriptor;
import ru.readdx.splitter.manifest.SplitManifest;
import ru.readdx.splitter.util.ColumnNameNormalizer;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

/**
 * Потоковая сегментация CSV-файла на фрагменты.
 * <p>
 * Исходный файл читается один раз, запись за записью, поэтому потребление памяти
 * не зависит от размера файла. Новый фрагмент начинается, когда текущий достиг
 * заданного размера, — всегда на границе записи, так что строки (в том числе
 * многострочные значения в кавычках) не разрываются.
 * <p>
 * Размер фрагмента выдерживается приблизительно: счётчик байтов отстаёт от
 * фактического размера на размер внутреннего буфера кодировщика (около 8 КБ),
 * плюс последняя запись может «перелезть» через порог.
 *
 * @since 1.0
 */
public class CsvFileSplitter {

    private static final Logger LOG = LoggerFactory.getLogger(CsvFileSplitter.class);

    /**
     * Выполняет сегментацию.
     *
     * @param config  параметры запуска
     * @param dialect диалект исходного файла
     * @return манифест (ещё не записанный на диск)
     * @throws SplitterException при ошибке чтения или записи
     */
    public SplitManifest split(SplitterConfig config, CsvDialect dialect) throws SplitterException {
        File input = config.getInputFile();
        File outputDir = config.getOutputDirectory();
        prepareOutputDirectory(outputDir);

        long startedAt = System.currentTimeMillis();
        SplitManifest manifest = new SplitManifest();
        manifest.setFormatVersion(Constants.MANIFEST_FORMAT_VERSION);
        manifest.setSourceFile(input.getAbsolutePath());
        manifest.setSourceSizeBytes(input.length());
        manifest.setDialect(DialectDescriptor.from(dialect));
        manifest.setChunkEncoding(Constants.CHUNK_ENCODING);
        manifest.setChunkHasHeader(config.isWriteChunkHeader());

        CsvRecordReader reader = null;
        ChunkState chunk = null;
        try {
            reader = openReader(input, dialect);

            List<String> columns;
            List<String> firstDataRecord = null;
            if (dialect.isHasHeader()) {
                List<String> header = reader.readRecord();
                columns = header == null
                        ? new ArrayList<String>()
                        : ColumnNameNormalizer.normalize(header);
            } else {
                firstDataRecord = reader.readRecord();
                columns = firstDataRecord == null
                        ? new ArrayList<String>()
                        : ColumnNameNormalizer.generate(firstDataRecord.size());
            }
            manifest.setColumns(columns);

            long totalRows = 0L;
            long irregularRows = 0L;
            int chunkIndex = 0;

            List<String> record = firstDataRecord != null ? firstDataRecord : reader.readRecord();
            while (record != null) {
                if (chunk == null) {
                    chunk = openChunk(outputDir, chunkIndex++, totalRows, columns, config.isWriteChunkHeader());
                }
                if (record.size() != columns.size()) {
                    irregularRows++;
                }
                chunk.writer.writeRecord(record);
                chunk.rows++;
                totalRows++;

                if (totalRows % Constants.PROGRESS_LOG_INTERVAL == 0) {
                    LOG.info("Обработано записей: {}, фрагментов: {}", totalRows, chunkIndex);
                }

                if (chunk.counter.getByteCount() >= config.getChunkSizeBytes()) {
                    manifest.getChunks().add(closeChunk(chunk));
                    chunk = null;
                }
                record = reader.readRecord();
            }
            if (chunk != null) {
                manifest.getChunks().add(closeChunk(chunk));
                chunk = null;
            }

            manifest.setTotalRows(totalRows);
            manifest.setIrregularRows(irregularRows);
            manifest.setUnterminatedQuotes(reader.getUnterminatedQuoteCount());
        } catch (IOException e) {
            throw new SplitterException("Ошибка при сегментации файла " + input.getAbsolutePath()
                    + ": " + e.getMessage(), e);
        } finally {
            if (chunk != null) {
                IOUtils.closeQuietly(chunk.writer);
            }
            IOUtils.closeQuietly(reader);
        }

        manifest.setElapsedMillis(System.currentTimeMillis() - startedAt);
        manifest.setCreatedAt(formatTimestamp(new Date()));
        LOG.info("Сегментация завершена: записей {}, фрагментов {}, нерегулярных записей {}, {} мс",
                manifest.getTotalRows(), manifest.getChunks().size(),
                manifest.getIrregularRows(), manifest.getElapsedMillis());
        return manifest;
    }

    private static void prepareOutputDirectory(File outputDir) throws SplitterException {
        if (outputDir.exists()) {
            if (!outputDir.isDirectory()) {
                throw new SplitterException("Выходной путь не является каталогом: " + outputDir.getAbsolutePath());
            }
            String[] existing = outputDir.list();
            if (existing != null && existing.length > 0) {
                throw new SplitterException("Выходной каталог не пуст: " + outputDir.getAbsolutePath());
            }
        } else if (!outputDir.mkdirs()) {
            throw new SplitterException("Не удалось создать выходной каталог: " + outputDir.getAbsolutePath());
        }
    }

    private static CsvRecordReader openReader(File input, CsvDialect dialect) throws IOException {
        InputStream in = new BufferedInputStream(new FileInputStream(input), Constants.IO_BUFFER_SIZE);
        try {
            long toSkip = dialect.getBomLength();
            while (toSkip > 0) {
                long skipped = in.skip(toSkip);
                if (skipped <= 0) {
                    break;
                }
                toSkip -= skipped;
            }
        } catch (IOException e) {
            IOUtils.closeQuietly(in);
            throw e;
        }
        // Некорректные байты заменяем символом U+FFFD, а не падаем:
        // для первичного анализа важнее дочитать файл до конца
        CharsetDecoder decoder = Charset.forName(dialect.getEncoding()).newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE);
        Reader reader = new InputStreamReader(in, decoder);
        return new CsvRecordReader(reader, dialect);
    }

    private static ChunkState openChunk(File outputDir, int index, long firstRow, List<String> columns,
                                        boolean writeHeader) throws IOException {
        String fileName = String.format(Constants.CHUNK_FILE_PATTERN, index);
        File file = new File(outputDir, fileName);
        // Порядок обёрток важен: счётчик стоит перед буфером, чтобы отставание было минимальным
        CountingOutputStream counter = new CountingOutputStream(
                new BufferedOutputStream(new FileOutputStream(file), Constants.IO_BUFFER_SIZE));
        CsvRecordWriter writer = new CsvRecordWriter(
                new OutputStreamWriter(counter, Charset.forName(Constants.CHUNK_ENCODING)));
        if (writeHeader && !columns.isEmpty()) {
            writer.writeRecord(columns);
        }
        LOG.debug("Открыт фрагмент {}", fileName);
        return new ChunkState(index, file, firstRow, counter, writer);
    }

    private static ChunkDescriptor closeChunk(ChunkState chunk) throws IOException {
        chunk.writer.close();
        return new ChunkDescriptor(chunk.index, chunk.file.getName(), chunk.firstRow, chunk.rows,
                chunk.file.length());
    }

    private static String formatTimestamp(Date date) {
        // SimpleDateFormat не потокобезопасен, поэтому создаём на каждый вызов
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'");
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(date);
    }

    /**
     * Состояние открытого фрагмента.
     */
    private static final class ChunkState {
        private final int index;
        private final File file;
        private final long firstRow;
        private final CountingOutputStream counter;
        private final CsvRecordWriter writer;
        private long rows;

        private ChunkState(int index, File file, long firstRow, CountingOutputStream counter,
                           CsvRecordWriter writer) {
            this.index = index;
            this.file = file;
            this.firstRow = firstRow;
            this.counter = counter;
            this.writer = writer;
        }
    }
}
