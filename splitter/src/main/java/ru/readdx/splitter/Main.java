package ru.readdx.splitter;

import org.apache.commons.cli.ParseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.readdx.splitter.cli.CommandLineParserFacade;
import ru.readdx.splitter.config.SplitterConfig;
import ru.readdx.splitter.dialect.CsvDialect;
import ru.readdx.splitter.dialect.DialectDetector;
import ru.readdx.splitter.dialect.HeuristicDialectDetector;
import ru.readdx.splitter.manifest.DialectDescriptor;
import ru.readdx.splitter.manifest.ManifestWriter;
import ru.readdx.splitter.manifest.SplitManifest;
import ru.readdx.splitter.split.CsvFileSplitter;

import java.io.File;
import java.io.PrintStream;
import java.io.UnsupportedEncodingException;

/**
 * Точка входа утилиты сегментации.
 * <p>
 * Контракт с вызывающей стороной (сервис профилирования на Python):
 * <ul>
 *     <li>в stdout печатается ровно одна строка — абсолютный путь к {@code manifest.json}
 *         (или JSON диалекта в режиме {@code --detect-only});</li>
 *     <li>журнал пишется в stderr;</li>
 *     <li>код возврата 0 — успех, 1 — неверные аргументы, 2 — ошибка обработки.</li>
 * </ul>
 *
 * @since 1.0
 */
public final class Main {

    private static final Logger LOG = LoggerFactory.getLogger(Main.class);

    static final int EXIT_OK = 0;
    static final int EXIT_USAGE = 1;
    static final int EXIT_FAILURE = 2;

    private Main() {
    }

    public static void main(String[] args) {
        System.exit(run(args, utf8(System.out), utf8(System.err)));
    }

    /**
     * Выполняет утилиту без вызова {@link System#exit(int)} — удобно для тестов.
     */
    static int run(String[] args, PrintStream out, PrintStream err) {
        CommandLineParserFacade cli = new CommandLineParserFacade();
        if (cli.isHelpRequested(args)) {
            out.print(cli.formatHelp());
            return EXIT_OK;
        }

        SplitterConfig config;
        try {
            config = cli.parse(args);
        } catch (ParseException e) {
            err.println("Ошибка: " + e.getMessage());
            err.println();
            err.print(cli.formatHelp());
            return EXIT_USAGE;
        }

        try {
            DialectDetector detector = new HeuristicDialectDetector();
            CsvDialect dialect = detector.detect(config);

            if (config.isDetectOnly()) {
                out.println(ManifestWriter.toJson(DialectDescriptor.from(dialect)).replace('\n', ' '));
                return EXIT_OK;
            }

            SplitManifest manifest = new CsvFileSplitter().split(config, dialect);
            File manifestFile = ManifestWriter.write(manifest, config.getOutputDirectory());
            out.println(manifestFile.getAbsolutePath());
            return EXIT_OK;
        } catch (SplitterException e) {
            LOG.error(e.getMessage(), e);
            err.println("Ошибка: " + e.getMessage());
            return EXIT_FAILURE;
        } catch (RuntimeException e) {
            LOG.error("Непредвиденная ошибка", e);
            err.println("Непредвиденная ошибка: " + e);
            return EXIT_FAILURE;
        }
    }

    private static PrintStream utf8(PrintStream stream) {
        try {
            return new PrintStream(stream, true, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            // UTF-8 поддерживается любой JVM
            throw new IllegalStateException(e);
        }
    }
}
