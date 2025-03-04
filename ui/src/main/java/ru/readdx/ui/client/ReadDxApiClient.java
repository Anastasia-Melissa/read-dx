package ru.readdx.ui.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import ru.readdx.ui.client.dto.ChunkDto;
import ru.readdx.ui.client.dto.DatasetDto;
import ru.readdx.ui.client.dto.DatasetPageDto;
import ru.readdx.ui.client.dto.ProfileDto;
import ru.readdx.ui.config.ReadDxProperties;
import ru.readdx.ui.config.RestClientConfig;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Клиент HTTP API сервиса профилирования.
 * <p>
 * Все ошибки транспорта и ответы с кодами 4xx/5xx приводятся к {@link ApiException}
 * с понятным пользователю сообщением (поле {@code detail} ответа FastAPI).
 *
 * @since 1.0
 */
@Component
public class ReadDxApiClient {

    private static final Logger LOG = LoggerFactory.getLogger(ReadDxApiClient.class);

    private static final ObjectMapper ERROR_MAPPER = new ObjectMapper();

    private final RestTemplate restTemplate;
    private final RestTemplate uploadRestTemplate;
    private final String baseUrl;

    public ReadDxApiClient(@Qualifier(RestClientConfig.API_REST_TEMPLATE) RestTemplate restTemplate,
                           @Qualifier(RestClientConfig.UPLOAD_REST_TEMPLATE) RestTemplate uploadRestTemplate,
                           ReadDxProperties properties) {
        this.restTemplate = restTemplate;
        this.uploadRestTemplate = uploadRestTemplate;
        this.baseUrl = StringUtils.removeEnd(properties.getApi().getBaseUrl(), "/");
    }

    public DatasetPageDto listDatasets(int limit, int offset, String status) {
        UriComponentsBuilder uri = UriComponentsBuilder.fromHttpUrl(baseUrl + "/datasets")
                .queryParam("limit", limit)
                .queryParam("offset", offset);
        if (StringUtils.isNotBlank(status)) {
            uri.queryParam("status", status);
        }
        URI target = uri.build().encode().toUri();
        try {
            return restTemplate.getForObject(target, DatasetPageDto.class);
        } catch (RestClientException e) {
            throw translate(e, "получение списка наборов");
        }
    }

    public DatasetDto getDataset(String id) {
        try {
            return restTemplate.getForObject(baseUrl + "/datasets/{id}", DatasetDto.class, id);
        } catch (RestClientException e) {
            throw translate(e, "получение набора " + id);
        }
    }

    public ProfileDto getProfile(String id) {
        try {
            return restTemplate.getForObject(baseUrl + "/datasets/{id}/profile", ProfileDto.class, id);
        } catch (RestClientException e) {
            throw translate(e, "получение профиля набора " + id);
        }
    }

    public List<ChunkDto> getChunks(String id) {
        try {
            return restTemplate.exchange(baseUrl + "/datasets/{id}/chunks", HttpMethod.GET, null,
                    new ParameterizedTypeReference<List<ChunkDto>>() {
                    }, id).getBody();
        } catch (RestClientException e) {
            throw translate(e, "получение фрагментов набора " + id);
        }
    }

    /**
     * Передаёт файл в API потоком, не загружая его целиком в память.
     *
     * @param file    содержимое файла; {@link Resource#contentLength()} должен быть дешёвым
     * @param options параметры обработки
     */
    public DatasetDto upload(Resource file, ProcessingOptions options) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<String, Object>();
        body.add("file", file);
        addIfPresent(body, "chunk_size_mb", options.getChunkSizeMb());
        addIfPresent(body, "encoding", options.getEncoding());
        addIfPresent(body, "delimiter", options.getDelimiter());
        addIfPresent(body, "has_header", options.getHasHeader());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        try {
            return uploadRestTemplate.postForObject(baseUrl + "/datasets",
                    new HttpEntity<MultiValueMap<String, Object>>(body, headers), DatasetDto.class);
        } catch (RestClientException e) {
            throw translate(e, "загрузка файла " + file.getFilename());
        }
    }

    public DatasetDto importFile(String path, ProcessingOptions options) {
        Map<String, Object> body = new HashMap<String, Object>();
        body.put("path", path);
        putIfPresent(body, "chunk_size_mb", options.getChunkSizeMb());
        putIfPresent(body, "encoding", options.getEncoding());
        putIfPresent(body, "delimiter", options.getDelimiter());
        putIfPresent(body, "has_header", options.getHasHeader());
        try {
            return restTemplate.postForObject(baseUrl + "/datasets/import", body, DatasetDto.class);
        } catch (RestClientException e) {
            throw translate(e, "импорт файла " + path);
        }
    }

    public void deleteDataset(String id) {
        try {
            restTemplate.delete(baseUrl + "/datasets/{id}", id);
        } catch (RestClientException e) {
            throw translate(e, "удаление набора " + id);
        }
    }

    /**
     * Копирует содержимое фрагмента из API в указанный поток без промежуточного буфера в памяти.
     */
    public void downloadChunk(String id, int index, final OutputStream target) {
        try {
            restTemplate.execute(baseUrl + "/datasets/{id}/chunks/{index}/download", HttpMethod.GET, null,
                    response -> {
                        StreamUtils.copy(response.getBody(), target);
                        return null;
                    }, id, index);
        } catch (RestClientException e) {
            throw translate(e, "скачивание фрагмента " + index + " набора " + id);
        }
    }

    /** @return {@code true}, если API отвечает на проверку здоровья */
    public boolean isAvailable() {
        try {
            restTemplate.getForObject(baseUrl + "/health", String.class);
            return true;
        } catch (RestClientException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ служебное

    private static void addIfPresent(MultiValueMap<String, Object> body, String key, Object value) {
        if (value != null && StringUtils.isNotBlank(String.valueOf(value))) {
            body.add(key, String.valueOf(value));
        }
    }

    private static void putIfPresent(Map<String, Object> body, String key, Object value) {
        if (value != null && StringUtils.isNotBlank(String.valueOf(value))) {
            body.put(key, value);
        }
    }

    ApiException translate(RestClientException e, String action) {
        if (e instanceof HttpStatusCodeException) {
            HttpStatusCodeException http = (HttpStatusCodeException) e;
            String detail = extractDetail(responseBody(http));
            int status = http.getRawStatusCode();
            if (status >= 500) {
                LOG.error("API вернул {} при операции «{}»: {}", status, action, detail);
            } else {
                LOG.debug("API вернул {} при операции «{}»: {}", status, action, detail);
            }
            return new ApiException(status, StringUtils.defaultIfBlank(detail, "Ошибка API: HTTP " + status), e);
        }
        if (e instanceof ResourceAccessException) {
            LOG.warn("API недоступен при операции «{}»: {}", action, e.getMessage());
            return new ApiException(ApiException.STATUS_UNAVAILABLE,
                    "Сервис профилирования недоступен (" + baseUrl + "). Проверьте, что он запущен.", e);
        }
        LOG.error("Ошибка при операции «{}»", action, e);
        return new ApiException(ApiException.STATUS_UNAVAILABLE, "Ошибка при обращении к сервису: " + e.getMessage(), e);
    }

    /**
     * Тело ответа с ошибкой. FastAPI отдаёт {@code application/json} без параметра charset,
     * а {@link HttpStatusCodeException#getResponseBodyAsString()} в этом случае декодирует
     * как ISO-8859-1 — русский текст превращается в «кракозябры». Для JSON кодировка
     * по умолчанию — UTF-8 (RFC 8259).
     */
    private static String responseBody(HttpStatusCodeException e) {
        Charset charset = StandardCharsets.UTF_8;
        HttpHeaders headers = e.getResponseHeaders();
        if (headers != null && headers.getContentType() != null && headers.getContentType().getCharset() != null) {
            charset = headers.getContentType().getCharset();
        }
        return new String(e.getResponseBodyAsByteArray(), charset);
    }

    /**
     * Достаёт текст ошибки из ответа FastAPI: {@code {"detail": "..."}}
     * или {@code {"detail": [{"msg": "...", "loc": [...]}, ...]}} для ошибок валидации.
     */
    static String extractDetail(String body) {
        if (StringUtils.isBlank(body)) {
            return null;
        }
        try {
            JsonNode detail = ERROR_MAPPER.readTree(body).path("detail");
            if (detail.isTextual()) {
                return detail.asText();
            }
            if (detail.isArray()) {
                StringBuilder message = new StringBuilder();
                for (JsonNode item : detail) {
                    if (message.length() > 0) {
                        message.append("; ");
                    }
                    JsonNode loc = item.path("loc");
                    if (loc.isArray() && loc.size() > 0) {
                        message.append(loc.get(loc.size() - 1).asText()).append(": ");
                    }
                    message.append(item.path("msg").asText());
                }
                return message.toString();
            }
        } catch (IOException ignored) {
            // тело не JSON — вернём как есть
        }
        return StringUtils.abbreviate(body, 500);
    }
}
