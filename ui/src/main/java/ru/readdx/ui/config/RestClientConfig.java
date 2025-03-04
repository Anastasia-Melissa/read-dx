package ru.readdx.ui.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategy;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.ResourceHttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.converter.support.AllEncompassingFormHttpMessageConverter;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Настройка HTTP-клиентов для обращения к API.
 * <p>
 * Используются два экземпляра {@link RestTemplate}:
 * обычный — для коротких запросов, и отдельный — для загрузки файлов,
 * который не буферизует тело запроса в памяти и имеет большой таймаут.
 * <p>
 * Конвертеры задаются явно, а не берутся из контекста: сервис на Python отдаёт
 * поля в snake_case, а глобальный ObjectMapper Spring Boot (которым пользуются
 * контроллеры самого интерфейса) менять нельзя.
 *
 * @since 1.0
 */
@Configuration
public class RestClientConfig {

    public static final String API_REST_TEMPLATE = "apiRestTemplate";
    public static final String UPLOAD_REST_TEMPLATE = "uploadRestTemplate";

    @Bean(name = API_REST_TEMPLATE)
    public RestTemplate apiRestTemplate(RestTemplateBuilder builder, ReadDxProperties properties) {
        ReadDxProperties.Api api = properties.getApi();
        final SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(api.getConnectTimeoutMs());
        factory.setReadTimeout(api.getReadTimeoutMs());
        return builder
                .requestFactory(() -> factory)
                .messageConverters(apiConverters())
                .build();
    }

    @Bean(name = UPLOAD_REST_TEMPLATE)
    public RestTemplate uploadRestTemplate(RestTemplateBuilder builder, ReadDxProperties properties) {
        ReadDxProperties.Api api = properties.getApi();
        final SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(api.getConnectTimeoutMs());
        factory.setReadTimeout(api.getUploadReadTimeoutMs());
        // По умолчанию SimpleClientHttpRequestFactory собирает всё тело запроса в памяти —
        // для файлов в несколько гигабайт это недопустимо. Включаем потоковую передачу.
        factory.setBufferRequestBody(false);
        factory.setChunkSize(64 * 1024);
        return builder
                .requestFactory(() -> factory)
                .messageConverters(apiConverters())
                .build();
    }

    private static List<HttpMessageConverter<?>> apiConverters() {
        ObjectMapper mapper = new ObjectMapper()
                .setPropertyNamingStrategy(PropertyNamingStrategy.SNAKE_CASE)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        mapper.findAndRegisterModules();

        List<HttpMessageConverter<?>> converters = new ArrayList<HttpMessageConverter<?>>();
        converters.add(new ByteArrayHttpMessageConverter());
        converters.add(new StringHttpMessageConverter(StandardCharsets.UTF_8));
        converters.add(new ResourceHttpMessageConverter(true));
        converters.add(new AllEncompassingFormHttpMessageConverter());
        converters.add(new MappingJackson2HttpMessageConverter(mapper));
        return converters;
    }
}
