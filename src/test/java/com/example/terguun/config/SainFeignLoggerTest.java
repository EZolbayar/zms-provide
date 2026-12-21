package com.example.terguun.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.Level;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.cloud.openfeign.FeignClientFactory;
import org.springframework.cloud.openfeign.FeignLoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.terguun.LogCapture;
import com.example.terguun.client.SainServiceClient;
import com.example.terguun.service.SainTokenService;

import feign.Logger;
import feign.Request;

/**
 * Сайн руу явсан хүсэлтийн log-д (log.txt) нэвтрэх токен орохгүйг шалгана. Хүсэлтийн бусад хэсэг
 * (зам, толгой, бие) алдааг шинжлэхэд хэрэгтэй тул хэвээр бичигдэнэ.
 */
class SainFeignLoggerTest {

    private static final String TOKEN = "eyJ-nuuts-token-123";

    @Test
    void requestLogOmitsAuthorizationTokenButKeepsTheRest() {
        Request request = Request.create(Request.HttpMethod.POST, "https://sain.test/upload-citizen",
                Map.of("Authorization", List.of("Bearer " + TOKEN), "Content-Type", List.of("application/json")),
                "{\"customer_data\":[]}".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8, null);

        try (LogCapture logs = new LogCapture(SainServiceClient.class, Level.DEBUG)) {
            new ExposedLogger().logFull(request);

            assertThat(logs.text())
                    .contains("POST https://sain.test/upload-citizen")
                    .contains("Content-Type: application/json")
                    .contains("{\"customer_data\":[]}")
                    .doesNotContain(TOKEN)
                    .doesNotContainIgnoringCase("Authorization");
        }
    }

    /** Сайн-ий Feign client-ууд энэ logger-ийг ашигладаг эсэх (SainClientConfig-ийн bean). */
    @Test
    void sainClientsUseTheRedactingLogger() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(FeignAutoConfiguration.class))
                .withUserConfiguration(FeignClientsOnly.class)
                .withPropertyValues("sain.baseUrl=http://localhost:1", "sain.login=/login")
                .run(context -> {
                    FeignLoggerFactory factory = context.getBean(FeignClientFactory.class)
                            .getInstance("sainServiceClient", FeignLoggerFactory.class);
                    assertThat(factory.create(SainServiceClient.class)).isInstanceOf(SainFeignLogger.class);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableFeignClients(clients = SainServiceClient.class)
    static class FeignClientsOnly {
        @Bean
        SainTokenService sainTokenService() {
            return mock(SainTokenService.class);
        }
    }

    /** logRequest нь protected тул дэд классаар дуудна. */
    private static final class ExposedLogger extends SainFeignLogger {
        ExposedLogger() {
            super(SainServiceClient.class);
        }

        void logFull(Request request) {
            logRequest("SainServiceClient#uploadCitizen()", Logger.Level.FULL, request);
        }
    }
}
