package ru.readdx.splitter;

/**
 * Общие константы модуля.
 *
 * @since 1.0
 */
public final class Constants {

    /** Версия формата файла манифеста. Увеличивать при несовместимых изменениях. */
    public static final int MANIFEST_FORMAT_VERSION = 1;

    /** Имя файла манифеста в выходном каталоге. */
    public static final String MANIFEST_FILE_NAME = "manifest.json";

    /** Шаблон имени файла фрагмента. */
    public static final String CHUNK_FILE_PATTERN = "chunk-%05d.csv";

    /** Кодировка, в которой записываются все фрагменты. */
    public static final String CHUNK_ENCODING = "UTF-8";

    /** Размер фрагмента по умолчанию, в мегабайтах. */
    public static final int DEFAULT_CHUNK_SIZE_MB = 64;

    /** Сколько байт из начала файла читается для определения формата. */
    public static final int DEFAULT_SAMPLE_SIZE_BYTES = 1024 * 1024;

    /** Сколько записей образца анализируется при определении формата. */
    public static final int MAX_SAMPLE_RECORDS = 200;

    /** Размер буфера потокового чтения. */
    public static final int IO_BUFFER_SIZE = 64 * 1024;

    /** Как часто (в записях) писать в журнал о ходе сегментации. */
    public static final long PROGRESS_LOG_INTERVAL = 1000000L;

    private Constants() {
        // утилитарный класс
    }
}
