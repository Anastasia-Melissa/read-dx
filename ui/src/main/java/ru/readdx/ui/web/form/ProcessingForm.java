package ru.readdx.ui.web.form;

import org.apache.commons.lang3.StringUtils;
import ru.readdx.ui.client.ProcessingOptions;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/**
 * Общие поля форм загрузки и импорта.
 *
 * @since 1.0
 */
public class ProcessingForm {

    public static final String HEADER_AUTO = "auto";
    public static final String HEADER_YES = "yes";
    public static final String HEADER_NO = "no";

    @Min(value = 1, message = "Размер фрагмента — от 1 МБ")
    @Max(value = 4096, message = "Размер фрагмента — не больше 4096 МБ")
    private Integer chunkSizeMb;

    @Size(max = 64, message = "Слишком длинное имя кодировки")
    private String encoding;

    /** Пусто — определить автоматически; иначе символ или слово tab/comma/semicolon/pipe. */
    @Size(max = 16)
    private String delimiter;

    @Pattern(regexp = "auto|yes|no")
    private String header = HEADER_AUTO;

    public ProcessingOptions toOptions() {
        ProcessingOptions options = new ProcessingOptions();
        options.setChunkSizeMb(chunkSizeMb);
        options.setEncoding(StringUtils.trimToNull(encoding));
        // Разделитель не обрезаем: пробел — допустимый разделитель
        options.setDelimiter(StringUtils.isEmpty(delimiter) ? null : delimiter);
        if (HEADER_YES.equals(header)) {
            options.setHasHeader(Boolean.TRUE);
        } else if (HEADER_NO.equals(header)) {
            options.setHasHeader(Boolean.FALSE);
        }
        return options;
    }

    public Integer getChunkSizeMb() {
        return chunkSizeMb;
    }

    public void setChunkSizeMb(Integer chunkSizeMb) {
        this.chunkSizeMb = chunkSizeMb;
    }

    public String getEncoding() {
        return encoding;
    }

    public void setEncoding(String encoding) {
        this.encoding = encoding;
    }

    public String getDelimiter() {
        return delimiter;
    }

    public void setDelimiter(String delimiter) {
        this.delimiter = delimiter;
    }

    public String getHeader() {
        return header;
    }

    public void setHeader(String header) {
        this.header = header;
    }
}
