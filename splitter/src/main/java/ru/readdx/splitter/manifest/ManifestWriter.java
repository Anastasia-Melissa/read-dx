package ru.readdx.splitter.manifest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import ru.readdx.splitter.Constants;
import ru.readdx.splitter.SplitterException;

import java.io.File;
import java.io.IOException;

/**
 * Сериализация манифеста и диалекта в JSON.
 *
 * @since 1.0
 */
public final class ManifestWriter {

    /** ObjectMapper потокобезопасен после настройки, поэтому храним один экземпляр. */
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);

    private ManifestWriter() {
    }

    /**
     * Записывает манифест в {@code manifest.json} в указанном каталоге.
     *
     * @return записанный файл
     */
    public static File write(SplitManifest manifest, File directory) throws SplitterException {
        File target = new File(directory, Constants.MANIFEST_FILE_NAME);
        File temp = new File(directory, Constants.MANIFEST_FILE_NAME + ".tmp");
        try {
            MAPPER.writeValue(temp, manifest);
        } catch (IOException e) {
            throw new SplitterException("Не удалось записать манифест " + temp.getAbsolutePath(), e);
        }
        // Пишем через временный файл, чтобы читатель никогда не увидел половину манифеста
        if (target.exists() && !target.delete()) {
            throw new SplitterException("Не удалось заменить существующий манифест " + target.getAbsolutePath());
        }
        if (!temp.renameTo(target)) {
            throw new SplitterException("Не удалось переименовать " + temp.getName() + " в " + target.getName());
        }
        return target;
    }

    public static String toJson(Object value) throws SplitterException {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (IOException e) {
            throw new SplitterException("Ошибка сериализации в JSON", e);
        }
    }
}
