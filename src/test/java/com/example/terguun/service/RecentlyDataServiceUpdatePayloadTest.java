package com.example.terguun.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.example.terguun.dto.RecentUploadItem;
import com.example.terguun.dto.SainUploadPayload;
import com.example.terguun.dto.sain.LoanInformation;
import com.example.terguun.model.Account;
import com.example.terguun.model.Customer;
import com.example.terguun.model.LoanInstallment;
import com.example.terguun.model.SainUploadLog;
import com.example.terguun.repository.AccountRepository;
import com.example.terguun.repository.CustomerRepository;
import com.example.terguun.repository.LoanInstallmentRepository;
import com.example.terguun.repository.SainUploadLogRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * ЗМС-д бүртгэлтэй зээлдэгчийн update payload (RTE1000-ийн засвар): xml_to_json_documentation-ийн дагуу
 * зөвхөн түлхүүр ба өөрчлөгдсөн мэдээлэл явж, нэр, хаяг, хуваарь зэрэг нь явахгүй байхыг шалгана.
 */
class RecentlyDataServiceUpdatePayloadTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final String CLIENT_ID = "00150";
    private static final String ACCOUNT_ID = "47000011";
    private static final LocalDateTime OPENED = LocalDateTime.of(2026, 6, 10, 10, 0);

    private final CustomerRepository customerRepository = mock(CustomerRepository.class);
    private final AccountRepository accountRepository = mock(AccountRepository.class);
    private final LoanInstallmentRepository loanInstallmentRepository = mock(LoanInstallmentRepository.class);
    private final SainUploadLogRepository uploadLogRepository = mock(SainUploadLogRepository.class);

    private RecentlyDataService service;

    @BeforeEach
    void setUp() {
        service = new RecentlyDataService(customerRepository, accountRepository, loanInstallmentRepository,
                uploadLogRepository);
        ReflectionTestUtils.setField(service, "loanStatusActive", "01");
        ReflectionTestUtils.setField(service, "loanStatusClosed", "02");
        ReflectionTestUtils.setField(service, "loanDecideStatus", "02");
        ReflectionTestUtils.setField(service, "loanScheduleType", "03");

        when(customerRepository.findAllById(any())).thenReturn(List.of(citizen()));
        when(uploadLogRepository.findRegisteredClientIds(any())).thenReturn(List.of(CLIENT_ID));
        // Сар бүр 100 000 төлөх 5 хуваарь: 1 000 000 → 500 000.
        when(loanInstallmentRepository.findByAccountIdIn(any())).thenReturn(List.of(
                installment(1, "900000"), installment(2, "800000"), installment(3, "700000"),
                installment(4, "600000"), installment(5, "500000")));
    }

    @Test
    void closedLoanSendsExactlyTheSpecClosingFields() throws Exception {
        givenAccount(activeLoan("0").toBuilder().accountStatus("C")
                .statusDate(LocalDateTime.of(2026, 12, 16, 9, 40)).build());

        SainUploadPayload payload = buildOne("CLOSED_LOAN");

        assertThat(payload.customerRegistered()).isTrue();
        assertThat(json(payload.update())).isEqualTo(MAPPER.readTree("""
                {"action": "update",
                 "c_civil_id": "123456789012",
                 "o_c_loan_information": [{
                     "action": "update",
                     "o_c_loan_contractno": "4700001100",
                     "o_c_loan_balance_lcy": "0.00",
                     "o_c_loan_balance_fcy": "0.00",
                     "o_c_loan_interest_balance_lcy": "0.00",
                     "o_c_loan_interest_balance_fcy": "0.00",
                     "o_c_loan_additional_interest_balance_lcy": "0.00",
                     "o_c_loan_additional_interest_balance_fcy": "0.00",
                     "o_c_loan_status": "02",
                     "o_c_loan_decide_status": "02",
                     "o_c_loan_paiddate": "2026-12-16"}]}
                """));
    }

    @Test
    void repaymentSendsNewBalanceAndOnlyUnreportedPayments() throws Exception {
        givenAccount(activeLoan("600000").toBuilder().interestBalance(new BigDecimal("1500")).build());
        // Өмнөх илгээлтийн үед үлдэгдэл 800 000 байсан: 1, 2-р төлөлт аль хэдийн очсон.
        givenLastUpload(new BigDecimal("800000"), LocalDateTime.of(2026, 9, 1, 0, 0));

        SainUploadPayload payload = buildOne("REPAYMENT");

        assertThat(json(payload.update())).isEqualTo(MAPPER.readTree("""
                {"action": "update",
                 "c_civil_id": "123456789012",
                 "o_c_loan_information": [{
                     "action": "update",
                     "o_c_loan_contractno": "4700001100",
                     "o_c_loan_balance_lcy": "600000.00",
                     "o_c_loan_balance_fcy": "0.00",
                     "o_c_loan_interest_balance_lcy": "1500.00",
                     "o_c_loan_interest_balance_fcy": "0.00",
                     "o_c_loan_additional_interest_balance_lcy": "0.00",
                     "o_c_loan_additional_interest_balance_fcy": "0.00",
                     "o_c_loan_transactions": {"o_c_loan_payment": [
                         {"action": "add", "o_c_payment_date": "2026-09-10 11:00:00.000000",
                          "o_c_payment_due_date": "2026-09-10", "o_c_payment_principal": "100000.00",
                          "o_c_payment_interest": "20000.00", "o_c_payment_additional": "0.00"},
                         {"action": "add", "o_c_payment_date": "2026-10-10 11:00:00.000000",
                          "o_c_payment_due_date": "2026-10-10", "o_c_payment_principal": "100000.00",
                          "o_c_payment_interest": "20000.00", "o_c_payment_additional": "0.00"}]}}]}
                """));
    }

    @Test
    void legacyUploadWithoutBalanceSkipsPaymentsMadeBeforeIt() {
        givenAccount(activeLoan("600000"));
        // ACCOUNTBALANCE хоосон хуучин бүртгэл: 3-р төлөлтийн (09-10) дараа илгээгдсэн.
        givenLastUpload(null, LocalDateTime.of(2026, 9, 20, 0, 0));

        SainUploadPayload payload = buildOne("REPAYMENT");

        JsonNode payments = json(payload.update()).at("/o_c_loan_information/0/o_c_loan_transactions/o_c_loan_payment");
        assertThat(payments.size()).isEqualTo(1);
        assertThat(payments.get(0).get("o_c_payment_due_date").asString()).isEqualTo("2026-10-10");
    }

    @Test
    void repaymentOfALoanAddedInTheSameBatchSendsNoPayments() {
        givenAccount(activeLoan("600000"));

        List<SainUploadPayload> payloads = service.buildForUpload(List.of(item("NEW_LOAN"), item("REPAYMENT")));

        JsonNode repaymentLoan = json(payloads.get(1).update()).at("/o_c_loan_information/0");
        assertThat(repaymentLoan.get("o_c_loan_balance_lcy").asString()).isEqualTo("600000.00");
        assertThat(repaymentLoan.has("o_c_loan_transactions")).isFalse();
    }

    @Test
    void repaymentOfALoanClosedSinceListingIsSentAsClosing() {
        givenAccount(activeLoan("0").toBuilder().accountStatus("C").build());

        JsonNode loan = json(buildOne("REPAYMENT").update()).at("/o_c_loan_information/0");

        assertThat(loan.get("o_c_loan_status").asString()).isEqualTo("02");
        assertThat(loan.has("o_c_loan_transactions")).isFalse();
    }

    @Test
    void newLoanOfARegisteredCustomerAddsTheFullLoanUnderAnUpdate() {
        givenAccount(activeLoan("1000000"));

        SainUploadPayload payload = buildOne("NEW_LOAN");

        JsonNode update = json(payload.update());
        assertThat(update.get("action").asString()).isEqualTo("update");
        assertThat(update.has("o_c_customer_name")).isFalse();
        assertThat(update.has("o_c_customer_bank_relation")).isFalse();
        assertThat(payload.update().getLoanInformation()).singleElement().isInstanceOfSatisfying(
                LoanInformation.class, loan -> {
                    assertThat(loan.getAction()).isEqualTo("add");
                    assertThat(loan.getLoanTransactions().getLoanSchedule()).hasSize(5);
                });
        // Шинэ зээлдэгчид илгээх бүтэн хэлбэр хэвээр.
        assertThat(payload.citizen().getAction()).isEqualTo("add");
    }

    @Test
    void legalEntityIsIdentifiedByRegnum() {
        when(customerRepository.findAllById(any())).thenReturn(List.of(citizen().toBuilder()
                .clientType(CustomerService.CLIENT_TYPE_LEGAL_ENTITY).orgPinId("6543210").build()));
        givenAccount(activeLoan("600000"));

        SainUploadPayload payload = buildOne("REPAYMENT");

        JsonNode update = json(payload.update());
        assertThat(payload.isEntity()).isTrue();
        assertThat(update.get("o_c_regnum").asString()).isEqualTo("6543210");
        assertThat(update.has("c_civil_id")).isFalse();
    }

    @Test
    void customerWithoutSuccessfulUploadIsNotRegistered() {
        when(uploadLogRepository.findRegisteredClientIds(any())).thenReturn(List.of());
        givenAccount(activeLoan("600000"));

        SainUploadPayload payload = buildOne("REPAYMENT");

        assertThat(payload.customerRegistered()).isFalse();
        assertThat(payload.canUpdate()).isTrue();
        assertThat(payload.accountBalance()).isEqualByComparingTo("600000");
    }

    @Test
    void missingCustomerFailsOnlyItsOwnRow() {
        givenAccount(activeLoan("600000"));
        RecentUploadItem missing = RecentUploadItem.builder().clientId("00994").accountId("42000310")
                .changeType("NEW_LOAN").build();

        List<SainUploadPayload> payloads = service.buildForUpload(List.of(missing, item("REPAYMENT")));

        assertThat(payloads).hasSize(2);
        assertThat(payloads.get(0).buildError()).contains("00994");
        assertThat(payloads.get(0).accountId()).isEqualTo("42000310");
        assertThat(payloads.get(1).buildError()).isNull();
        assertThat(payloads.get(1).citizen()).isNotNull();
    }

    private SainUploadPayload buildOne(String changeType) {
        return service.buildForUpload(List.of(item(changeType))).get(0);
    }

    private static RecentUploadItem item(String changeType) {
        return RecentUploadItem.builder().clientId(CLIENT_ID).accountId(ACCOUNT_ID).changeType(changeType).build();
    }

    private void givenAccount(Account account) {
        when(accountRepository.findAllById(any())).thenReturn(List.of(account));
    }

    private void givenLastUpload(BigDecimal accountBalance, LocalDateTime uploadedOn) {
        when(uploadLogRepository.findBySuccessTrueAndAccountIdIn(any())).thenReturn(List.of(
                SainUploadLog.builder().accountId(ACCOUNT_ID).success(true)
                        .accountBalance(new BigDecimal("900000")).uploadedOn(uploadedOn.minusMonths(1)).build(),
                SainUploadLog.builder().accountId(ACCOUNT_ID).success(true)
                        .accountBalance(accountBalance).uploadedOn(uploadedOn).build()));
    }

    private static JsonNode json(Object value) {
        return MAPPER.readTree(MAPPER.writeValueAsString(value));
    }

    private static Customer citizen() {
        return Customer.builder()
                .customerId(CLIENT_ID)
                .clientType(CustomerService.CLIENT_TYPE_CITIZEN)
                .clientName("Бат-Эрдэнэ")
                .civilId("123456789012")
                .pinId("АА12345678")
                .build();
    }

    private static Account activeLoan(String balance) {
        return Account.builder()
                .accountId(ACCOUNT_ID)
                .clientId(CLIENT_ID)
                .accountStatus("A")
                .balance(new BigDecimal(balance))
                .appliedAmount(new BigDecimal("1000000"))
                .openDate(OPENED)
                .createdOn(OPENED)
                .modifiedOn(OPENED.plusMonths(6))
                .build();
    }

    /** n-р сарын хуваарь: 10-ны өдөр төлөх, төлсөн бол тэр өдрийн 11 цагт мөр өөрчлөгдсөн. */
    private static LoanInstallment installment(long n, String afterBalance) {
        LocalDateTime due = OPENED.plusMonths(n);
        return LoanInstallment.builder()
                .accountId(ACCOUNT_ID)
                .installmentId(n)
                .dueDate(due)
                .principal(new BigDecimal("100000"))
                .interest(new BigDecimal("20000"))
                .afterBalance(new BigDecimal(afterBalance))
                .createdOn(OPENED)
                .modifiedOn(due.plusHours(1))
                .build();
    }
}
