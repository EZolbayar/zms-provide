package com.example.terguun.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.example.terguun.client.SainTokenClient;
import com.example.terguun.dto.sain.SainToken;

class SainTokenServiceTest {

    private static final Instant START = Instant.parse("2026-12-20T08:00:00Z");

    private final SainTokenClient client = mock(SainTokenClient.class);
    private SainTokenService service;

    @BeforeEach
    void setUp() {
        service = new SainTokenService(client);
        setTime(START);
    }

    @Test
    void reusesTokenUntilInvalidated() {
        when(client.getToken(any())).thenReturn(token("opaque-1"), token("opaque-2"));

        assertThat(service.getToken()).isEqualTo("opaque-1");
        setTime(START.plus(Duration.ofDays(30)));
        assertThat(service.getToken()).isEqualTo("opaque-1");
        verify(client, times(1)).getToken(any());

        service.invalidate();

        assertThat(service.getToken()).isEqualTo("opaque-2");
        verify(client, times(2)).getToken(any());
    }

    @Test
    void refreshesJwtShortlyBeforeItExpires() {
        Instant expiresAt = START.plus(Duration.ofMinutes(10));
        String first = jwt(expiresAt);
        String second = jwt(expiresAt.plus(Duration.ofMinutes(10)));
        when(client.getToken(any())).thenReturn(token(first), token(second));

        assertThat(service.getToken()).isEqualTo(first);

        setTime(expiresAt.minus(SainTokenService.EXPIRY_MARGIN).minusSeconds(1));
        assertThat(service.getToken()).isEqualTo(first);

        setTime(expiresAt.minus(SainTokenService.EXPIRY_MARGIN));
        assertThat(service.getToken()).isEqualTo(second);
        verify(client, times(2)).getToken(any());
    }

    @Test
    void failsClearlyWhenLoginReturnsNoToken() {
        when(client.getToken(any())).thenReturn(token(null));

        assertThatThrownBy(service::getToken).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void readsExpiryOnlyFromJwt() {
        assertThat(SainTokenService.jwtExpiry(jwt(START))).isEqualTo(START);
        assertThat(SainTokenService.jwtExpiry("opaque-token")).isNull();
        assertThat(SainTokenService.jwtExpiry("a.%%%.c")).isNull();
        assertThat(SainTokenService.jwtExpiry(encode("{}") + "." + encode("{\"sub\":\"x\"}") + ".sig")).isNull();
    }

    private void setTime(Instant now) {
        ReflectionTestUtils.setField(service, "clock", Clock.fixed(now, ZoneOffset.UTC));
    }

    private static SainToken.Response token(String value) {
        return SainToken.Response.builder().token(value).build();
    }

    private static String jwt(Instant expiresAt) {
        return encode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}") + "."
                + encode("{\"sub\":\"provider\",\"exp\":" + expiresAt.getEpochSecond() + "}") + ".signature";
    }

    private static String encode(String json) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
