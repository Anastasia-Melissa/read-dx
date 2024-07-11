package ru.readdx.ui.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Настройки интерфейса (префикс {@code readdx} в application.properties).
 *
 * @since 1.0
 */
@ConfigurationProperties(prefix = "readdx")
public class ReadDxProperties {

    private final Api api = new Api();
    private final Ui ui = new Ui();

    public Api getApi() {
        return api;
    }

    public Ui getUi() {
        return ui;
    }

    /**
     * Подключение к HTTP API сервиса профилирования.
     */
    public static class Api {

        /** Базовый адрес API, без завершающей косой черты. */
        private String baseUrl = "http://localhost:8000";
        private int connectTimeoutMs = 3000;
        private int readTimeoutMs = 60000;
        /** Таймаут чтения для загрузки файлов: передача нескольких гигабайт идёт долго. */
        private int uploadReadTimeoutMs = 3600000;

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public int getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        public void setConnectTimeoutMs(int connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public int getReadTimeoutMs() {
            return readTimeoutMs;
        }

        public void setReadTimeoutMs(int readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
        }

        public int getUploadReadTimeoutMs() {
            return uploadReadTimeoutMs;
        }

        public void setUploadReadTimeoutMs(int uploadReadTimeoutMs) {
            this.uploadReadTimeoutMs = uploadReadTimeoutMs;
        }
    }

    /**
     * Параметры отображения.
     */
    public static class Ui {

        private int pageSize = 20;
        /** Период опроса статуса обрабатываемого набора на странице набора. */
        private int pollIntervalMs = 2000;

        public int getPageSize() {
            return pageSize;
        }

        public void setPageSize(int pageSize) {
            this.pageSize = pageSize;
        }

        public int getPollIntervalMs() {
            return pollIntervalMs;
        }

        public void setPollIntervalMs(int pollIntervalMs) {
            this.pollIntervalMs = pollIntervalMs;
        }
    }
}
