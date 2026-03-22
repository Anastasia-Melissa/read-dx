package ru.readdx.ui.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;
import ru.readdx.ui.client.ApiException;

import javax.servlet.http.HttpServletResponse;

/**
 * Преобразует ошибки API в страницу ошибки с подходящим HTTP-кодом.
 *
 * @since 1.0
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ModelAndView handleApiException(ApiException e, HttpServletResponse response) {
        HttpStatus status;
        String title;
        if (e.isNotFound()) {
            status = HttpStatus.NOT_FOUND;
            title = "Не найдено";
        } else if (e.isUnavailable()) {
            status = HttpStatus.SERVICE_UNAVAILABLE;
            title = "Сервис недоступен";
        } else if (e.isConflict()) {
            status = HttpStatus.CONFLICT;
            title = "Операция сейчас невозможна";
        } else {
            status = HttpStatus.BAD_GATEWAY;
            title = "Ошибка сервиса профилирования";
        }

        ModelAndView view = new ModelAndView("error");
        view.setStatus(status);
        view.addObject("status", status.value());
        view.addObject("title", title);
        view.addObject("message", e.getMessage());
        if (response.isCommitted()) {
            // Ответ уже начал отправляться (например, при скачивании фрагмента) — страницу не показать
            return null;
        }
        return view;
    }
}
