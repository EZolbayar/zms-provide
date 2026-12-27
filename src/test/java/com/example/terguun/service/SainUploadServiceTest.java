package com.example.terguun.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.example.terguun.client.SainServiceClient;
import com.example.terguun.dto.SainUploadPayload;
import com.example.terguun.dto.sain.CitizenUploadRequest;
import com.example.terguun.dto.sain.CitizenUploadResponse;
import com.example.terguun.dto.sain.CustomerData;
import com.example.terguun.dto.sain.CustomerUpdateData;
import com.example.terguun.exception.SainException;
import com.example.terguun.model.SainUploadLog;
import com.example.terguun.repository.SainUploadLogRepository;

import feign.FeignException;
import feign.Request;

/**
 * Сайн руу илгээх дүрэм: 401 үед токеныг шинэчилж нэг удаа дахин илгээх, ЗМС-д бүртгэлтэй зээлдэгчийг
 * update-ээр илгээх (RTE1000 үед add-аас update руу шилжих).
 */
class SainUploadServiceTest {

    private static final String OK_BODY = "{\"success\":true}";
    private static final String ALREADY_REGISTERED_BODY = "{\"success\":false,\"errors\":{\"123456789012\":\"RTE1000\"}}";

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

    @Test
    void sendsUpdateDirectlyForRegisteredCustomer() {
        when(client.uploadCitizen(any())).thenReturn(OK_BODY);
        SainUploadPayload payload = payload("00150", "47000011", true);

        service.upload(List.of(payload), "admin");

        assertThat(sentCustomers(1)).containsExactly(payload.update());
    }

    @Test
    void retriesAsUpdateWhenSainSaysCustomerIsAlreadyRegistered() {
        when(client.uploadCitizen(any())).thenReturn(ALREADY_REGISTERED_BODY, OK_BODY);
        SainUploadPayload payload = payload("00150", "47000011", false);

        List<CitizenUploadResponse> responses = service.upload(List.of(payload), "admin");

        assertThat(responses).singleElement().extracting(CitizenUploadResponse::getSuccess).isEqualTo(true);
        ArgumentCaptor<CitizenUploadRequest> requests = ArgumentCaptor.forClass(CitizenUploadRequest.class);
        verify(client, times(2)).uploadCitizen(requests.capture());
        assertThat(requests.getAllValues()).extracting(request -> (Object) request.getCustomerData().get(0))
                .containsExactly(payload.citizen(), payload.update());
        String retryPatch = requests.getAllValues().get(1).getPatchNumber();
        // Эхний patch Сайн дээр бүртгэгдсэн байж болох тул (DBE1036) дахин оролдлого шинэ дугаартай.
        assertThat(retryPatch).isNotEqualTo(requests.getAllValues().get(0).getPatchNumber());

        // Бүртгэлд зөвхөн сүүлчийн (амжилттай) оролдлого.
        assertThat(savedLogs()).singleElement().satisfies(log -> {
            assertThat(log.getSuccess()).isTrue();
            assertThat(log.getPatchNumber()).isEqualTo(retryPatch);
            assertThat(log.getAccountBalance()).isEqualByComparingTo("600000");
        });
    }

    @Test
    void sendsLaterRowsOfACustomerAddedInTheSameBatchAsUpdate() {
        when(client.uploadCitizen(any())).thenReturn(OK_BODY);
        SainUploadPayload first = payload("00150", "47000011", false);
        SainUploadPayload second = payload("00150", "47000012", false);
        SainUploadPayload otherCustomer = payload("00151", "47000013", false);

        service.upload(List.of(first, second, otherCustomer), "admin");

        assertThat(sentCustomers(3)).containsExactly(first.citizen(), second.update(), otherCustomer.citizen());
    }

    @Test
    void otherErrorsAreNotRetriedAndDoNotRegisterTheCustomer() {
        when(client.uploadCitizen(any())).thenReturn("{\"success\":false,\"errors\":{\"NaN\":\"RTE1017\"}}");
        SainUploadPayload first = payload("00150", "47000011", false);
        SainUploadPayload second = payload("00150", "47000012", false);

        List<CitizenUploadResponse> responses = service.upload(List.of(first, second), "admin");

        assertThat(responses).extracting(CitizenUploadResponse::getSuccess).containsExactly(false, false);
        assertThat(sentCustomers(2)).containsExactly(first.citizen(), second.citizen());
    }

    @Test
    void rowThatCouldNotBeBuiltIsLoggedAsFailedWithoutStoppingTheOthers() {
        when(client.uploadCitizen(any())).thenReturn(OK_BODY);
        SainUploadPayload first = payload("00150", "47000011", false);
        SainUploadPayload broken = SainUploadPayload.failed("00994", "42000310", "NEW_LOAN", "Харилцагч олдсонгүй, id: 00994");
        SainUploadPayload last = payload("00151", "47000013", false);

        List<CitizenUploadResponse> responses = service.upload(List.of(first, broken, last), "admin");

        assertThat(responses).extracting(CitizenUploadResponse::getSuccess).containsExactly(true, false, true);
        assertThat(responses.get(1).getErrors()).containsExactly("Харилцагч олдсонгүй, id: 00994");
        assertThat(sentCustomers(2)).containsExactly(first.citizen(), last.citizen());
        assertThat(savedLogs().get(1)).satisfies(log -> {
            assertThat(log.getSuccess()).isFalse();
            assertThat(log.getAccountId()).isEqualTo("42000310");
            assertThat(log.getErrorMessage()).isEqualTo("Харилцагч олдсонгүй, id: 00994");
        });
    }

    /** Сайн рүү илгээсэн customer_data-ийн ганц элементүүд, илгээсэн дарааллаар. */
    private List<Object> sentCustomers(int expectedCalls) {
        ArgumentCaptor<CitizenUploadRequest> requests = ArgumentCaptor.forClass(CitizenUploadRequest.class);
        verify(client, times(expectedCalls)).uploadCitizen(requests.capture());
        return requests.getAllValues().stream().map(request -> (Object) request.getCustomerData().get(0)).toList();
    }

    private List<SainUploadLog> savedLogs() {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<SainUploadLog>> logs = ArgumentCaptor.forClass(Iterable.class);
        verify(logRepository).saveAll(logs.capture());
        List<SainUploadLog> result = new ArrayList<>();
        logs.getValue().forEach(result::add);
        return result;
    }

    /** Add, update хоёр хэлбэрийг ялгагдахуйц (дансны дугаартай) бэлдэнэ. */
    private static SainUploadPayload payload(String clientId, String accountId, boolean registered) {
        return new SainUploadPayload(
                CustomerData.builder().action("add").customerName("add-" + accountId).build(),
                null,
                CustomerUpdateData.builder().action("update").civilId("update-" + accountId).build(),
                registered,
                clientId,
                accountId,
                "REPAYMENT",
                "1",
                LocalDateTime.of(2026, 12, 16, 9, 40),
                new BigDecimal("600000"),
                null);
    }

    private List<CitizenUploadResponse> uploadOne() {
        return service.upload(List.of(new SainUploadPayload(CustomerData.builder().build(), null, null, false,
                null, null, null, null, null, null, null)), "admin");
    }

    private static FeignException.Unauthorized unauthorized() {
        Request request = Request.create(Request.HttpMethod.POST, "https://sain.test/upload-citizen", Map.of(),
                null, StandardCharsets.UTF_8, null);
        return new FeignException.Unauthorized("401 Unauthorized", request, null, Map.of());
    }
}
