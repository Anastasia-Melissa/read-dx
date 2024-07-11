package ru.readdx.ui;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import ru.readdx.ui.config.ReadDxProperties;

/**
 * Точка входа веб-интерфейса Read DX.
 *
 * @since 1.0
 */
@SpringBootApplication
@EnableConfigurationProperties(ReadDxProperties.class)
public class ReadDxUiApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReadDxUiApplication.class, args);
    }
}
