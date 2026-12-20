package com.example.terguun.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.example.terguun.client.SainServiceClient;
import com.example.terguun.dto.SainUploadPayload;
import com.example.terguun.dto.sain.CitizenUploadRequest;
import com.example.terguun.dto.sain.CitizenUploadResponse;
import com.example.terguun.dto.sain.CustomerData;
import com.example.terguun.exception.SainException;
import com.example.terguun.repository.SainUploadLogRepository;

import feign.FeignException;
import feign.Request;

/** Сайн 401 буцаахад токеныг шинэчилж, нэг удаа дахин илгээхийг шалгана. */
class SainUploadServiceTest {

    private static final String OK_BODY = "{\"success\":true}";

    private final SainServiceClient client = mock(SainServiceClient.class);
    private final SainUploadLogRepository logRepository = mock(SainUploadLogRepository.class);
    private final SainTokenService tokenService = mock(SainTokenService.class);
    private final SainUploadService service = new SainUploadService(client, logRepository, tokenService);

    @Test
    void retriesWithSamePatchNumberAfterTokenExpired() {
        when(client.uploadCitizen(any())).thenThrow(unauthorized()).thenReturn(OK_BODY);

        List<CitizenUploadResponse> responses = uploadOne();

        assertThat(responses).singleElement().extracting(CitizenUploadResponse::getSuccess).isEqualTo(true);
        verify(tokenService, times(1)).invalidate();

        ArgumentCaptor<CitizenUploadRequest> requests = ArgumentCaptor.forClass(CitizenUploadRequest.class);
        verify(client, times(2)).uploadCitizen(requests.capture());
        assertThat(requests.getAllValues()).extracting(CitizenUploadRequest::getPatchNumber).doesNotContainNull()
                .containsOnly(requests.getAllValues().get(0).getPatchNumber());
    }

    @Test
    void retriesOnlyOnce() {
        when(client.uploadCitizen(any())).thenThrow(unauthorized(), unauthorized()).thenReturn(OK_BODY);

        List<CitizenUploadResponse> responses = uploadOne();

        assertThat(responses).singleElement().extracting(CitizenUploadResponse::getSuccess).isEqualTo(false);
        verify(client, times(2)).uploadCitizen(any());
    }

    @Test
    void doesNotRetryOtherErrors() {
        when(client.uploadCitizen(any())).thenThrow(new SainException("сайн сервис алдаа", "url"))
                .thenReturn(OK_BODY);

        List<CitizenUploadResponse> responses = uploadOne();

        assertThat(responses).singleElement().extracting(CitizenUploadResponse::getSuccess).isEqualTo(false);
        verify(client, times(1)).uploadCitizen(any());
        verify(tokenService, never()).invalidate();
    }

    private List<CitizenUploadResponse> uploadOne() {
        return service.upload(List.of(SainUploadPayload.ofCitizen(CustomerData.builder().build())), "admin");
    }

    private static FeignException.Unauthorized unauthorized() {
        Request request = Request.create(Request.HttpMethod.POST, "https://sain.test/upload-citizen", Map.of(),
                null, StandardCharsets.UTF_8, null);
        return new FeignException.Unauthorized("401 Unauthorized", request, null, Map.of());
    }
}
