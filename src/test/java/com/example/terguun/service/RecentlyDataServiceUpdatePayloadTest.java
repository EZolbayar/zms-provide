package com.example.terguun.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.example.terguun.dto.LoanRepayment;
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
import com.example.terguun.repository.LoanRepaymentRepository;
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
    private final LoanRepaymentRepository loanRepaymentRepository = mock(LoanRepaymentRepository.class);
    private final SainUploadLogRepository uploadLogRepository = mock(SainUploadLogRepository.class);

    private RecentlyDataService service;

    @BeforeEach
    void setUp() {
        service = new RecentlyDataService(customerRepository, accountRepository, loanInstallmentRepository,
                loanRepaymentRepository, uploadLogRepository);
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
        // Эхний 4 сарыг графикийн өдөр нь төлсөн.
        givenRepayments(repayment(1, "100000"), repayment(2, "100000"), repayment(3, "100000"),
                repayment(4, "100000"));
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

    /** Хэрэглэгчийн log дээр төлбөр бүр 0.00 дүнтэй, зээл олгосон огноотой явж байсан. */
    @Test
    void newLoanReportsOriginalScheduleAndRealPayments() {
        givenAccount(activeLoan("650000"));
        givenRepayments(repayment(1, "100000"),
                // 2-р хуваарийг хугацаа хэтрүүлж, торгуультай, хоёр хэсэг төлсөн.
                new LoanRepayment(ACCOUNT_ID, LocalDate.of(2026, 8, 15), LocalDateTime.of(2026, 8, 16, 9, 30),
                        new BigDecimal("60000"), new BigDecimal("20000"), new BigDecimal("1500")),
                new LoanRepayment(ACCOUNT_ID, LocalDate.of(2026, 8, 15), LocalDateTime.of(2026, 8, 16, 9, 30),
                        new BigDecimal("40000"), BigDecimal.ZERO, BigDecimal.ZERO),
                // Нэг дор 1.5 хуваарь төлсөн.
                new LoanRepayment(ACCOUNT_ID, LocalDate.of(2026, 9, 10), LocalDateTime.of(2026, 9, 10, 12, 0),
                        new BigDecimal("150000"), new BigDecimal("20000"), BigDecimal.ZERO));

        JsonNode transactions = json(buildOne("NEW_LOAN").citizen()).at("/o_c_loan_information/0/o_c_loan_transactions");

        assertThat(texts(transactions.get("o_c_loan_schedule"), "o_c_schedule_principal"))
                .hasSize(5).containsOnly("100000.00");
        JsonNode payments = transactions.get("o_c_loan_payment");
        assertThat(texts(payments, "o_c_payment_principal"))
                .containsExactly("100000.00", "60000.00", "40000.00", "150000.00");
        assertThat(texts(payments, "o_c_payment_additional")).containsExactly("0.00", "1500.00", "0.00", "0.00");
        assertThat(texts(payments, "o_c_payment_due_date"))
                .containsExactly("2026-07-10", "2026-08-10", "2026-08-10", "2026-09-10");
        assertThat(texts(payments, "o_c_payment_date")).containsExactly("2026-07-10 11:00:00.000000",
                "2026-08-15 09:30:00.000000", "2026-08-15 09:30:00.000001", "2026-09-10 12:00:00.000000");
    }

    /** Үлдэгдэл буураагүй (зөвхөн хүү) төлөлт ч дараагийн илгээлтэд орно. */
    @Test
    void interestOnlyPaymentAfterLastUploadIsReported() {
        givenAccount(activeLoan("600000"));
        givenRepayments(repayment(4, "100000"), repayment(5, "0"));
        givenLastUpload(new BigDecimal("600000"), LocalDateTime.of(2026, 10, 20, 0, 0));

        JsonNode payments = json(buildOne("REPAYMENT").update())
                .at("/o_c_loan_information/0/o_c_loan_transactions/o_c_loan_payment");

        assertThat(texts(payments, "o_c_payment_due_date")).containsExactly("2026-11-10");
        assertThat(texts(payments, "o_c_payment_interest")).containsExactly("20000.00");
    }

    /** Banker төлөлт бүртгэхдээ MODIFIEDON-ыг хөдөлгөдөггүй: төлөлтийг гүйлгээнээс нь олж жагсаана. */
    @Test
    void listsRepaymentFoundOnlyInTheLedgerUntilItIsReported() {
        givenAccount(activeLoan("600000"));
        when(loanRepaymentRepository.findAccountIdsPaidSince(any())).thenReturn(java.util.Set.of(ACCOUNT_ID));

        givenLastUpload(new BigDecimal("700000"), LocalDateTime.of(2026, 9, 20, 0, 0));
        assertThat(service.buildForRecentChanges()).singleElement()
                .satisfies(row -> assertThat(row.getChangeType()).isEqualTo("REPAYMENT"));

        givenLastUpload(new BigDecimal("600000"), LocalDateTime.of(2026, 10, 20, 0, 0));
        assertThat(service.buildForRecentChanges()).isEmpty();
    }

    /** Дугаараар татсан мөр жагсаалтын замаар явна: RTE1000 гарвал update болгох мэдээлэл нь бэлэн байна. */
    @Test
    void manualFetchReturnsTheLatestActiveLoanAsAnUploadableRow() {
        Account older = activeLoan("600000").toBuilder().accountId("OLD").createdOn(OPENED.minusYears(1)).build();
        when(accountRepository.findByClientIdIn(any())).thenReturn(List.of(older, activeLoan("600000")));
        givenAccount(activeLoan("600000"));

        assertThat(service.findByClients(List.of(CLIENT_ID, "99999"))).singleElement().satisfies(row -> {
            assertThat(row.getAccountId()).isEqualTo(ACCOUNT_ID);
            assertThat(row.getClientId()).isEqualTo(CLIENT_ID);
            assertThat(row.getChangeType()).isEqualTo("NEW_LOAN");
            assertThat(buildOne(row.getChangeType()).canUpdate()).isTrue();
        });
    }

    @Test
    void manualFetchOfAReportedLoanSendsOnlyItsCurrentState() {
        givenLastUpload(new BigDecimal("700000"), LocalDateTime.of(2026, 9, 20, 0, 0));

        when(accountRepository.findByClientIdIn(any())).thenReturn(List.of(activeLoan("600000")));
        assertThat(service.findByClients(List.of(CLIENT_ID)).get(0).getChangeType()).isEqualTo("REPAYMENT");

        when(accountRepository.findByClientIdIn(any()))
                .thenReturn(List.of(activeLoan("0").toBuilder().accountStatus("C").build()));
        assertThat(service.findByClients(List.of(CLIENT_ID)).get(0).getChangeType()).isEqualTo("CLOSED_LOAN");
    }

    private void givenRepayments(LoanRepayment... repayments) {
        when(loanRepaymentRepository.findByAccountIdIn(any())).thenReturn(List.of(repayments));
    }

    /** n-р хуваарийн өдөр 11 цагт хийсэн төлөлт. */
    private static LoanRepayment repayment(long n, String principal) {
        LocalDateTime paid = OPENED.plusMonths(n).plusHours(1);
        return new LoanRepayment(ACCOUNT_ID, paid.toLocalDate(), paid, new BigDecimal(principal),
                new BigDecimal("20000"), BigDecimal.ZERO);
    }

    private static List<String> texts(JsonNode array, String field) {
        List<String> result = new ArrayList<>();
        array.forEach(node -> result.add(node.get(field).asString()));
        return result;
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

    /** n-р сарын хуваарь: 10-ны өдөр төлөх. Төлсөн ч мөрийн огноо өөрчлөгддөггүй. */
    private static LoanInstallment installment(long n, String afterBalance) {
        LocalDateTime due = OPENED.plusMonths(n);
        return LoanInstallment.builder()
                .accountId(ACCOUNT_ID)
                .installmentId(n)
                .dueDate(due)
                // Banker төлөгдсөн мөрийн PRINCIPAL-ийг 0 болгодог, анхны дүн нь ORIGINALPRINCIPAL-д үлдэнэ.
                .principal(BigDecimal.ZERO)
                .originalPrincipal(new BigDecimal("100000"))
                .interest(new BigDecimal("20000"))
                .afterBalance(new BigDecimal(afterBalance))
                .createdOn(OPENED)
                .modifiedOn(OPENED)
                .build();
    }
}
