package ru.readdx.ui.client;

/**
 * Ошибка при обращении к API сервиса профилирования.
 * <p>
 * {@link #getStatus()} — HTTP-код ответа API или {@code 0}, если API недоступен.
 *
 * @since 1.0
 */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = -2786311745013322610L;

    public static final int STATUS_UNAVAILABLE = 0;

    private final int status;

    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    public ApiException(int status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public int getStatus() {
        return status;
    }

    public boolean isNotFound() {
        return status == 404;
    }

    public boolean isConflict() {
        return status == 409;
    }

    public boolean isUnavailable() {
        return status == STATUS_UNAVAILABLE;
    }
}
