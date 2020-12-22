package ru.readdx.splitter.cli;

import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.HelpFormatter;
import org.apache.commons.cli.Option;
import org.apache.commons.cli.OptionGroup;
import org.apache.commons.cli.Options;
import org.apache.commons.cli.ParseException;
import org.apache.commons.lang3.StringUtils;
import ru.readdx.splitter.config.SplitterConfig;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * Разбор аргументов командной строки в {@link SplitterConfig}.
 *
 * @since 1.0
 */
public final class CommandLineParserFacade {

    public static final String OPT_INPUT = "input";
    public static final String OPT_OUTPUT = "output";
    public static final String OPT_CHUNK_SIZE = "chunk-size-mb";
    public static final String OPT_SAMPLE_SIZE = "sample-size-kb";
    public static final String OPT_ENCODING = "encoding";
    public static final String OPT_DELIMITER = "delimiter";
    public static final String OPT_HEADER = "header";
    public static final String OPT_NO_HEADER = "no-header";
    public static final String OPT_NO_CHUNK_HEADER = "no-chunk-header";
    public static final String OPT_DETECT_ONLY = "detect-only";
    public static final String OPT_HELP = "help";

    private static final String USAGE = "java -jar read-dx-splitter.jar --input <файл> --output <каталог> [параметры]";

    private final Options options;

    public CommandLineParserFacade() {
        this.options = buildOptions();
    }

    /**
     * @return {@code true}, если среди аргументов есть {@code --help}
     */
    public boolean isHelpRequested(String[] args) {
        for (String arg : args) {
            if ("-h".equals(arg) || ("--" + OPT_HELP).equals(arg)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Разбирает аргументы.
     *
     * @throws ParseException при некорректных аргументах; сообщение пригодно для показа пользователю
     */
    public SplitterConfig parse(String[] args) throws ParseException {
        CommandLine line = new DefaultParser().parse(options, args);

        boolean detectOnly = line.hasOption(OPT_DETECT_ONLY);
        SplitterConfig.Builder builder = SplitterConfig.builder()
                .inputFile(new File(line.getOptionValue(OPT_INPUT)))
                .detectOnly(detectOnly)
                .writeChunkHeader(!line.hasOption(OPT_NO_CHUNK_HEADER));

        if (line.hasOption(OPT_OUTPUT)) {
            builder.outputDirectory(new File(line.getOptionValue(OPT_OUTPUT)));
        } else if (!detectOnly) {
            throw new ParseException("Параметр --" + OPT_OUTPUT + " обязателен, если не указан --" + OPT_DETECT_ONLY);
        }

        if (line.hasOption(OPT_CHUNK_SIZE)) {
            long mb = parsePositiveLong(line.getOptionValue(OPT_CHUNK_SIZE), OPT_CHUNK_SIZE);
            builder.chunkSizeBytes(mb * 1024L * 1024L);
        }
        if (line.hasOption(OPT_SAMPLE_SIZE)) {
            long kb = parsePositiveLong(line.getOptionValue(OPT_SAMPLE_SIZE), OPT_SAMPLE_SIZE);
            if (kb > 64L * 1024L) {
                throw new ParseException("Размер образца не может превышать 64 МБ");
            }
            builder.sampleSizeBytes((int) (kb * 1024L));
        }
        if (line.hasOption(OPT_ENCODING)) {
            builder.encoding(StringUtils.trimToNull(line.getOptionValue(OPT_ENCODING)));
        }
        if (line.hasOption(OPT_DELIMITER)) {
            builder.delimiter(parseDelimiter(line.getOptionValue(OPT_DELIMITER)));
        }
        if (line.hasOption(OPT_HEADER)) {
            builder.hasHeader(Boolean.TRUE);
        } else if (line.hasOption(OPT_NO_HEADER)) {
            builder.hasHeader(Boolean.FALSE);
        }

        try {
            return builder.build();
        } catch (IllegalStateException e) {
            throw new ParseException(e.getMessage());
        }
    }

    public String formatHelp() {
        StringWriter out = new StringWriter();
        PrintWriter writer = new PrintWriter(out);
        new HelpFormatter().printHelp(writer, 100, USAGE, "\nПараметры:", options, 2, 4,
                "\nКоды возврата: 0 — успех, 1 — неверные аргументы, 2 — ошибка обработки.");
        writer.flush();
        return out.toString();
    }

    /**
     * Разделитель можно передать символом или словом: {@code tab}, {@code \t},
     * {@code comma}, {@code semicolon}, {@code pipe}.
     */
    static char parseDelimiter(String raw) throws ParseException {
        if (raw == null || raw.isEmpty()) {
            throw new ParseException("Пустой разделитель");
        }
        String value = raw.trim().toLowerCase();
        if ("\\t".equals(value) || "tab".equals(value) || "\t".equals(raw)) {
            return '\t';
        }
        if ("comma".equals(value)) {
            return ',';
        }
        if ("semicolon".equals(value)) {
            return ';';
        }
        if ("pipe".equals(value)) {
            return '|';
        }
        if (raw.length() != 1) {
            throw new ParseException("Разделитель должен быть одним символом: " + raw);
        }
        char c = raw.charAt(0);
        if (c == '\n' || c == '\r') {
            throw new ParseException("Перевод строки не может быть разделителем");
        }
        return c;
    }

    private static long parsePositiveLong(String raw, String optionName) throws ParseException {
        try {
            long value = Long.parseLong(raw.trim());
            if (value <= 0) {
                throw new ParseException("Значение --" + optionName + " должно быть положительным");
            }
            return value;
        } catch (NumberFormatException e) {
            throw new ParseException("Значение --" + optionName + " должно быть целым числом: " + raw);
        }
    }

    private static Options buildOptions() {
        Options options = new Options();
        options.addOption(Option.builder("i").longOpt(OPT_INPUT).hasArg().argName("файл").required()
                .desc("исходный CSV-файл").build());
        options.addOption(Option.builder("o").longOpt(OPT_OUTPUT).hasArg().argName("каталог")
                .desc("каталог для фрагментов и манифеста (должен быть пустым или отсутствовать)").build());
        options.addOption(Option.builder("s").longOpt(OPT_CHUNK_SIZE).hasArg().argName("МБ")
                .desc("целевой размер фрагмента, по умолчанию 64").build());
        options.addOption(Option.builder().longOpt(OPT_SAMPLE_SIZE).hasArg().argName("КБ")
                .desc("объём образца для определения формата, по умолчанию 1024").build());
        options.addOption(Option.builder("e").longOpt(OPT_ENCODING).hasArg().argName("кодировка")
                .desc("кодировка исходного файла (по умолчанию определяется автоматически)").build());
        options.addOption(Option.builder("d").longOpt(OPT_DELIMITER).hasArg().argName("символ")
                .desc("разделитель полей: символ, tab, comma, semicolon, pipe").build());

        OptionGroup header = new OptionGroup();
        header.addOption(Option.builder().longOpt(OPT_HEADER).desc("первая строка — заголовок").build());
        header.addOption(Option.builder().longOpt(OPT_NO_HEADER).desc("заголовка нет").build());
        options.addOptionGroup(header);

        options.addOption(Option.builder().longOpt(OPT_NO_CHUNK_HEADER)
                .desc("не записывать строку заголовка в каждый фрагмент").build());
        options.addOption(Option.builder().longOpt(OPT_DETECT_ONLY)
                .desc("только определить формат и вывести его в JSON").build());
        options.addOption(Option.builder("h").longOpt(OPT_HELP).desc("показать эту справку").build());
        return options;
    }
}
