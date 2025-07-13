package ru.readdx.ui.web.form;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * Форма регистрации файла, уже лежащего на сервере в каталоге импорта.
 *
 * @since 1.0
 */
public class ImportForm extends ProcessingForm {

    @NotBlank(message = "Укажите путь к файлу")
    @Size(max = 1024)
    private String path;

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }
}
