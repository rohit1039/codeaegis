package com.codeaegis.backend.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.Executor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.web.client.RestClient;

@Configuration
public class AppConfig {

    @Bean
    public RestClient.Builder restClientBuilder() {
        return RestClient.builder();
    }

    @Bean
    public OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> oauth2TokenResponseClient() {

        RestClient restClient = RestClient.builder()
                                          .requestFactory(new JdkClientHttpRequestFactory())
                                          .configureMessageConverters(converters -> {
                                              converters.disableDefaults();
                                              converters.addCustomConverter(new FormHttpMessageConverter());
                                              converters.addCustomConverter(
                                                      new OAuth2AccessTokenResponseHttpMessageConverter());
                                          })
                                          .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
                                          .build();

        var tokenClient = new RestClientAuthorizationCodeTokenResponseClient();

        tokenClient.setRestClient(restClient);

        return tokenClient;
    }

    @Bean(name = "indexExecutor")
    public Executor indexingExecutor() {

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("index-");
        executor.initialize();

        return executor;
    }

    @Bean
    public ObjectMapper objectMapper() {
        return new ObjectMapper();
    }

    @Bean
    public Executor securityScanExecutor() {

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("security-scan-");
        executor.initialize();

        return executor;
    }

    @Bean
    public TextEncryptor tokenEncryptor() {
        return Encryptors.noOpText();
    }
}
