package ru.readdx.splitter.dialect;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.readdx.splitter.Constants;
import ru.readdx.splitter.SplitterException;
import ru.readdx.splitter.config.SplitterConfig;
import ru.readdx.splitter.io.CsvRecordReader;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.UnsupportedCharsetException;
import java.util.ArrayList;
import java.util.List;

/**
 * Эвристическое определение диалекта по образцу из начала файла.
 * <p>
 * Файл целиком не читается: анализируется только первый
 * {@link SplitterConfig#getSampleSizeBytes()} байт.
 *
 * @since 1.0
 */
public class HeuristicDialectDetector implements DialectDetector {

    private static final Logger LOG = LoggerFactory.getLogger(HeuristicDialectDetector.class);

    private final EncodingDetector encodingDetector;
    private final QuoteGuesser quoteGuesser;
    private final DelimiterGuesser delimiterGuesser;
    private final HeaderGuesser headerGuesser;

    public HeuristicDialectDetector() {
        this(new EncodingDetector(), new QuoteGuesser(), new DelimiterGuesser(), new HeaderGuesser());
    }

    public HeuristicDialectDetector(EncodingDetector encodingDetector,
                                    QuoteGuesser quoteGuesser,
                                    DelimiterGuesser delimiterGuesser,
                                    HeaderGuesser headerGuesser) {
        this.encodingDetector = encodingDetector;
        this.quoteGuesser = quoteGuesser;
        this.delimiterGuesser = delimiterGuesser;
        this.headerGuesser = headerGuesser;
    }

    @Override
    public CsvDialect detect(SplitterConfig config) throws SplitterException {
        File file = config.getInputFile();
        if (!file.isFile()) {
            throw new SplitterException("Входной файл не найден: " + file.getAbsolutePath());
        }

        byte[] sample = new byte[config.getSampleSizeBytes()];
        int length;
        try {
            length = readSample(file, sample);
        } catch (IOException e) {
            throw new SplitterException("Не удалось прочитать начало файла " + file.getAbsolutePath(), e);
        }
        boolean truncated = length < file.length();

        EncodingDetector.Result encoding = resolveEncoding(config.getEncoding(), sample, length);
        String text = decode(sample, encoding, length);

        char quote = quoteGuesser.guessQuote(text);
        char escape = quoteGuesser.guessEscape(text, quote);
        char delimiter = config.getDelimiter() != null
                ? config.getDelimiter()
                : delimiterGuesser.guess(text, quote, escape, truncated);
        if (delimiter == quote) {
            // Явно заданный разделитель совпал с кавычкой — меняем кавычку
            quote = quote == '"' ? '\'' : '"';
            escape = quote;
        }

        boolean hasHeader;
        if (config.getHasHeader() != null) {
            hasHeader = config.getHasHeader();
        } else {
            List<List<String>> records = sampleRecords(text, delimiter, quote, escape, truncated);
            hasHeader = headerGuesser.guess(records);
        }

        CsvDialect dialect = CsvDialect.builder()
                .encoding(encoding.getEncoding())
                .bomLength(encoding.getBomLength())
                .delimiter(delimiter)
                .quoteChar(quote)
                .escapeChar(escape)
                .hasHeader(hasHeader)
                .build();
        LOG.info("Определён диалект файла {}: {}", file.getName(), dialect);
        return dialect;
    }

    private EncodingDetector.Result resolveEncoding(String forced, byte[] sample, int length)
            throws SplitterException {
        if (forced == null) {
            return encodingDetector.detect(sample, length);
        }
        Charset charset;
        try {
            charset = Charset.forName(forced);
        } catch (IllegalCharsetNameException e) {
            throw new SplitterException("Некорректное имя кодировки: " + forced, e);
        } catch (UnsupportedCharsetException e) {
            throw new SplitterException("Кодировка не поддерживается: " + forced, e);
        }
        // BOM пропускаем, только если он соответствует заданной кодировке
        EncodingDetector.Result bom = encodingDetector.detectBom(sample, length);
        int bomLength = 0;
        if (bom != null && Charset.forName(bom.getEncoding()).equals(charset)) {
            bomLength = bom.getBomLength();
        }
        return new EncodingDetector.Result(charset.name(), bomLength);
    }

    private static int readSample(File file, byte[] sample) throws IOException {
        InputStream in = new FileInputStream(file);
        try {
            int total = 0;
            int n;
            while (total < sample.length && (n = in.read(sample, total, sample.length - total)) != -1) {
                total += n;
            }
            return total;
        } finally {
            in.close();
        }
    }

    private static String decode(byte[] sample, EncodingDetector.Result encoding, int length) {
        CharsetDecoder decoder = Charset.forName(encoding.getEncoding()).newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE);
        int offset = encoding.getBomLength();
        try {
            return decoder.decode(ByteBuffer.wrap(sample, offset, Math.max(0, length - offset))).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            // При режиме REPLACE не возникает
            throw new IllegalStateException(e);
        }
    }

    private static List<List<String>> sampleRecords(String text, char delimiter, char quote, char escape,
                                                    boolean truncated) {
        List<List<String>> records = new ArrayList<List<String>>();
        CsvRecordReader reader = new CsvRecordReader(new StringReader(text), delimiter, quote, escape);
        try {
            List<String> record;
            while ((record = reader.readRecord()) != null && records.size() <= Constants.MAX_SAMPLE_RECORDS) {
                records.add(record);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        if (truncated && records.size() > 1) {
            records.remove(records.size() - 1);
        }
        return records;
    }
}
