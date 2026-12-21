package com.example.terguun.config;

import java.time.Duration;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.openfeign.FeignLoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.terguun.client.SainClientErrorDecoder;
import com.example.terguun.service.SainTokenService;

import feign.Logger;
import feign.Request;
import feign.RequestInterceptor;
@Configuration
public class SainClientConfig {

    @Value("${sain.login}")
    private String loginPath;

     @Bean(name = "sainLoggerLevel")
    Logger.Level loggerLevel() {
        return Logger.Level.FULL;
    }

    /** Authorization толгойг (токеныг) log-д бичихгүй. SainFeignLogger харна уу. */
    @Bean(name = "sainFeignLoggerFactory")
    FeignLoggerFactory sainFeignLoggerFactory() {
        return SainFeignLogger::new;
    }

    @Bean(name = "sainErrorDecoder")
    SainClientErrorDecoder sainClientErrorDecoder() {
        return new SainClientErrorDecoder();
    }

    @Bean(name = "sainRequestOptions")
    Request.Options sainRequestOptions() {
        Duration connectTimeout = Duration.ofMinutes(4);
        Duration readTimeout = Duration.ofMinutes(4);
        return new Request.Options(connectTimeout, readTimeout, true);
    }

    @Bean(name = "sainAuthRequestInterceptor")
    RequestInterceptor sainAuthRequestInterceptor(ObjectProvider<SainTokenService> sainTokenService) {
        return requestTemplate -> {
            
            if (requestTemplate.url() != null && requestTemplate.url().contains(loginPath)) {
                return;
            }
            requestTemplate.header("Authorization", "Bearer " + sainTokenService.getObject().getToken());
        };
    }

}
