package com.example.terguun.config;

import org.springframework.http.HttpHeaders;

import feign.slf4j.Slf4jLogger;

/**
 * Сайн руу явсан хүсэлт, хариуг log-д бүтнээр нь бичнэ (Logger.Level.FULL), зөвхөн Authorization
 * толгойг алгасна. Токен log-д орвол log.txt-ийг авсан хэн ч түүгээр Сайн руу хандах боломжтой болно.
 */
class SainFeignLogger extends Slf4jLogger {

    SainFeignLogger(Class<?> type) {
        super(type);
    }

    @Override
    protected boolean shouldLogRequestHeader(String header) {
        return !HttpHeaders.AUTHORIZATION.equalsIgnoreCase(header);
    }
}
