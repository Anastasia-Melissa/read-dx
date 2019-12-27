package ru.readdx.splitter.dialect;

import ru.readdx.splitter.SplitterException;
import ru.readdx.splitter.config.SplitterConfig;

/**
 * Определение параметров формата CSV-файла.
 *
 * @since 1.0
 */
public interface DialectDetector {

    /**
     * Определяет диалект входного файла из конфигурации.
     * Параметры, явно заданные в конфигурации, имеют приоритет над эвристиками.
     *
     * @param config параметры запуска
     * @return определённый диалект
     * @throws SplitterException если файл не удалось прочитать
     */
    CsvDialect detect(SplitterConfig config) throws SplitterException;
}
