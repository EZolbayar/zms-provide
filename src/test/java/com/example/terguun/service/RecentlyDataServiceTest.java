package com.example.terguun.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.example.terguun.dto.RecentCustomerData;
import com.example.terguun.dto.RecentUploadItem;
import com.example.terguun.dto.SainUploadPayload;
import com.example.terguun.model.Account;
import com.example.terguun.model.Customer;
import com.example.terguun.repository.AccountRepository;
import com.example.terguun.repository.CustomerRepository;
import com.example.terguun.repository.LoanInstallmentRepository;
import com.example.terguun.repository.LoanRepaymentRepository;
import com.example.terguun.repository.SainUploadLogRepository;

/**
 * "Нийлүүлэх мэдээлэл" жагсаалт: нэг харилцагчийн олон зээл тус бүрдээ гарч тусдаа илгээгдэх, жагсаалтын
 * эхлэх цэг анхны илгээлтээс тогтмол байхыг шалгана. Илгээгдсэн эсэхийн шүүлт AccountRepositoryTest-д.
 */
class RecentlyDataServiceTest {

    private static final String CLIENT_ID = "00150";
    private static final LocalDateTime NOW = LocalDateTime.now();

    private final CustomerRepository customerRepository = mock(CustomerRepository.class);
    private final AccountRepository accountRepository = mock(AccountRepository.class);
    private final LoanInstallmentRepository loanInstallmentRepository = mock(LoanInstallmentRepository.class);
    private final SainUploadLogRepository uploadLogRepository = mock(SainUploadLogRepository.class);

    private RecentlyDataService service;

    private final Account olderLoan = loan("47000011", NOW.minusHours(5));
    private final Account newerLoan = loan("47000012", NOW.minusHours(1));

    @BeforeEach
    void setUp() {
        service = new RecentlyDataService(customerRepository, accountRepository, loanInstallmentRepository,
                mock(LoanRepaymentRepository.class), uploadLogRepository);
        ReflectionTestUtils.setField(service, "lookbackHours", 24);

        when(customerRepository.findAllById(any())).thenReturn(List.of(Customer.builder()
                .customerId(CLIENT_ID)
                .clientType(CustomerService.CLIENT_TYPE_CITIZEN)
                .clientName("БАТ-ЭРДЭНЭ")
                .build()));
        when(accountRepository.findPendingNewLoans(any(), eq("NEW_LOAN"))).thenReturn(List.of(olderLoan, newerLoan));
        when(accountRepository.findPendingClosedLoans(any(), anyString(), anyString())).thenReturn(List.of());
        when(accountRepository.findPendingRepayments(any(), anyString())).thenReturn(List.of());
    }

    @Test
    void listsEveryNewLoanOfTheSameClient() {
        List<RecentCustomerData> rows = service.buildForRecentChanges();

        assertThat(rows).extracting(RecentCustomerData::getAccountId)
                .containsExactlyInAnyOrder("47000011", "47000012");
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.getClientId()).isEqualTo(CLIENT_ID);
            assertThat(row.getChangeType()).isEqualTo("NEW_LOAN");
        });
    }

    @Test
    void startsFromLookbackBeforeTheFirstUpload() {
        LocalDateTime firstUpload = NOW.minusDays(40);
        when(uploadLogRepository.findFirstUploadedOn()).thenReturn(firstUpload);

        service.buildForRecentChanges();

        // Анхны илгээлтээс хойш хэдэн өдөр өнгөрсөн ч эхлэх цэг хөдлөхгүй.
        LocalDateTime expected = firstUpload.minusHours(24);
        verify(accountRepository).findPendingNewLoans(expected, "NEW_LOAN");
        verify(accountRepository).findPendingClosedLoans(expected, "C", "CLOSED_LOAN");
        verify(accountRepository).findPendingRepayments(expected, "A");
    }

    @Test
    void showsLastLookbackHoursBeforeAnythingWasUploaded() {
        when(uploadLogRepository.findFirstUploadedOn()).thenReturn(null);

        assertThat(service.reportingStart()).isCloseTo(LocalDateTime.now().minusHours(24),
                within(1, ChronoUnit.MINUTES));
    }

    @Test
    void loadsCustomersInChunksBelowSqlServerParameterLimit() {
        List<Account> backlog = IntStream.range(0, 2500)
                .mapToObj(i -> loan("A" + i, NOW).toBuilder().clientId(String.format("%05d", i)).build())
                .toList();
        when(accountRepository.findPendingNewLoans(any(), eq("NEW_LOAN"))).thenReturn(backlog);

        assertThat(service.buildForRecentChanges()).hasSize(2500);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> chunks = ArgumentCaptor.forClass(List.class);
        verify(customerRepository, times(3)).findAllById(chunks.capture());
        assertThat(chunks.getAllValues()).allSatisfy(
                chunk -> assertThat(chunk).hasSizeLessThanOrEqualTo(RecentlyDataService.IN_CLAUSE_CHUNK));
        assertThat(chunks.getAllValues().stream().mapToInt(List::size).sum()).isEqualTo(2500);
    }

    @Test
    void buildsASeparatePayloadPerLoan() {
        when(accountRepository.findAllById(any())).thenReturn(List.of(olderLoan, newerLoan));

        List<SainUploadPayload> payloads = service.buildForUpload(List.of(
                RecentUploadItem.builder().clientId(CLIENT_ID).accountId("47000011").changeType("NEW_LOAN").build(),
                RecentUploadItem.builder().clientId(CLIENT_ID).accountId("47000012").changeType("NEW_LOAN").build()));

        assertThat(payloads).extracting(SainUploadPayload::accountId).containsExactly("47000011", "47000012");
        assertThat(payloads).extracting(payload -> payload.citizen().getLoanInformation().get(0).getContractNo())
                .containsExactly("4700001100", "4700001200");
    }

    private static Account loan(String accountId, LocalDateTime createdOn) {
        return Account.builder()
                .accountId(accountId)
                .clientId(CLIENT_ID)
                .accountStatus("A")
                .balance(new BigDecimal("1000000"))
                .appliedAmount(new BigDecimal("1000000"))
                .openDate(createdOn)
                .createdOn(createdOn)
                .modifiedOn(createdOn)
                .build();
    }
}
