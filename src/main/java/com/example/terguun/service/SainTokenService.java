package com.example.terguun.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.terguun.client.SainTokenClient;
import com.example.terguun.dto.sain.SainToken;

import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Сайн-ий API-д нэвтрэх токеныг хадгалж, шаардлагатай үед шинэчилнэ.
 *
 * - Токен JWT бөгөөд "exp" талбартай бол хугацаа дуусахаас EXPIRY_MARGIN-ий өмнө шинээр авна.
 * - Хугацааг мэдэх боломжгүй (JWT биш) токеныг Сайн 401 буцаах хүртэл хэрэглэнэ. 401 ирэхэд
 *   SainUploadService нь invalidate() дуудаж, шинэ токеноор дахин оролдоно.
 */
@Log4j2
@Service
@RequiredArgsConstructor
public class SainTokenService {

    /** Хүсэлт замдаа байх хооронд токены хугацаа дуусахаас сэргийлж арай эрт шинэчилнэ. */
    static final Duration EXPIRY_MARGIN = Duration.ofMinutes(1);

    private static final ObjectMapper JWT_MAPPER = JsonMapper.builder().build();

    private final SainTokenClient sainClient;

    @Value("${sain.username}")
    private String username;

    @Value("${sain.password}")
    private String password;

    /** Тестэд цагийг удирдахын тулд талбар болгов. */
    private Clock clock = Clock.systemUTC();

    /** this-ээр хамгаалагдсан. */
    private CachedToken cached;

    public synchronized String getToken() {
        if (cached == null || !cached.isUsableAt(clock.instant())) {
            cached = fetchToken();
        }
        return cached.value();
    }

    /** Сайн токеныг хүлээн авахаа больсон (401) үед дуудна: дараагийн getToken() шинээр нэвтэрнэ. */
    public synchronized void invalidate() {
        cached = null;
    }

    private CachedToken fetchToken() {
        SainToken.Response response = sainClient.getToken(SainToken.Request.builder()
                .username(username)
                .password(password)
                .build());
        String token = response == null ? null : response.getToken();
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("Сайн-ий нэвтрэлтийн хариунд токен ирсэнгүй");
        }
        Instant expiresAt = jwtExpiry(token);
        log.info("Сайн-ий шинэ токен авлаа. Хүчинтэй хугацаа: {}", expiresAt == null ? "тодорхойгүй" : expiresAt);
        return new CachedToken(token, expiresAt);
    }

    /**
     * JWT-ийн payload (header.payload.signature-ийн дунд хэсэг, base64url JSON)-аас "exp" (секундээр)
     * уншина. JWT биш, эсвэл exp байхгүй бол null.
     */
    static Instant jwtExpiry(String token) {
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return null;
        }
        try {
            JsonNode exp = JWT_MAPPER.readTree(Base64.getUrlDecoder().decode(parts[1])).get("exp");
            return exp != null && exp.canConvertToLong() ? Instant.ofEpochSecond(exp.asLong()) : null;
        } catch (RuntimeException ex) {
            log.debug("Сайн-ий токеныг JWT гэж уншиж чадсангүй: {}", ex.getMessage());
            return null;
        }
    }

    private record CachedToken(String value, Instant expiresAt) {
        boolean isUsableAt(Instant now) {
            return expiresAt == null || now.isBefore(expiresAt.minus(EXPIRY_MARGIN));
        }
    }
}
