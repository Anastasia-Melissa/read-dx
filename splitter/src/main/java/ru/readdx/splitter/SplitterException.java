package ru.readdx.splitter;

/**
 * Проверяемое исключение модуля сегментации.
 * <p>
 * Выбрасывается при любой ошибке, после которой обработку файла
 * продолжать нельзя: файл не найден, неподдерживаемая кодировка,
 * ошибка ввода-вывода при записи фрагментов и т.п.
 *
 * @since 1.0
 */
public class SplitterException extends Exception {

    private static final long serialVersionUID = 4417390311522845651L;

    public SplitterException(String message) {
        super(message);
    }

    public SplitterException(String message, Throwable cause) {
        super(message, cause);
    }
}
