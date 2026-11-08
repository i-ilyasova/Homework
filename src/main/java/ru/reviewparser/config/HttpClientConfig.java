package ru.reviewparser.config;

import java.time.Duration;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.DefaultUriBuilderFactory;

/**
 * HTTP-клиент (RestTemplate) для обращения к API ЛитРес.
 */
@Configuration
public class HttpClientConfig {

    private static final String USER_AGENT = "review-parser/1.0 (educational project)";

    @Bean
    public RestTemplate sourceRestTemplate(RestTemplateBuilder builder, ParserProperties properties) {
        // кодируем значения параметров целиком: в курсоре пагинации бывают '+', '/' и '='
        DefaultUriBuilderFactory uriFactory = new DefaultUriBuilderFactory(properties.sourceBaseUrl());
        uriFactory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.TEMPLATE_AND_VALUES);
        return builder
                .uriTemplateHandler(uriFactory)
                .defaultHeader(HttpHeaders.USER_AGENT, USER_AGENT)
                .connectTimeout(Duration.ofSeconds(10))
                .readTimeout(Duration.ofSeconds(20))
                .build();
    }
}
