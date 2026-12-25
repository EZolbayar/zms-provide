package com.example.terguun.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import com.example.terguun.model.Account;
import com.example.terguun.model.SainUploadLog;

/**
 * "Нийлүүлэх мэдээлэл" жагсаалтын асуулгууд: илгээгдээгүй өөрчлөлт хугацаа өнгөрсөн ч гарч, амжилттай
 * илгээгдсэн нь хасагдахыг H2 (санах ойн сан) дээр шалгана.
 */
@DataJpaTest
@TestPropertySource(properties = {
        // resources/schema.sql нь SQL Server-ийн синтакстай тул H2-д зориулсан хүснэгтүүдээр солино.
        "spring.sql.init.schema-locations=classpath:h2/account-repository-schema.sql",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect" })
class AccountRepositoryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 20, 12, 0);
    private static final LocalDateTime SINCE = NOW.minusDays(30);

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private SainUploadLogRepository logs;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void newLoansStayUntilUploadedSuccessfully() {
        insertAccount("A-OLD", "A", "500", NOW.minusDays(10), NOW.minusDays(10));
        insertAccount("A-SENT", "A", "500", NOW.minusDays(5), NOW.minusDays(5));
        insertAccount("A-FAILED", "A", "500", NOW.minusDays(5), NOW.minusDays(5));
        insertAccount("A-BEFORE", "A", "500", SINCE.minusDays(1), SINCE.minusDays(1));
        saveLog("A-SENT", "NEW_LOAN", true, NOW.minusDays(4), NOW.minusDays(5));
        saveLog("A-FAILED", "NEW_LOAN", false, NOW.minusDays(4), NOW.minusDays(5));
        // Өөр төрлийн амжилттай илгээлт шинэ зээлийн мөрийг хасахгүй.
        saveLog("A-OLD", "REPAYMENT", true, NOW.minusDays(4), NOW.minusDays(10));

        assertThat(ids(accounts.findPendingNewLoans(SINCE, "NEW_LOAN")))
                .containsExactlyInAnyOrder("A-OLD", "A-FAILED");
    }

    @Test
    void closedLoansStayUntilUploadedSuccessfully() {
        insertAccount("C-PENDING", "C", "0", NOW.minusDays(60), NOW.minusDays(8));
        insertAccount("C-SENT", "C", "0", NOW.minusDays(60), NOW.minusDays(8));
        insertAccount("C-BALANCE", "C", "10", NOW.minusDays(60), NOW.minusDays(8));
        insertAccount("A-ACTIVE", "A", "0", NOW.minusDays(60), NOW.minusDays(8));
        saveLog("C-SENT", "CLOSED_LOAN", true, NOW.minusDays(7), NOW.minusDays(8));

        assertThat(ids(accounts.findPendingClosedLoans(SINCE, "C", "CLOSED_LOAN"))).containsExactly("C-PENDING");
    }

    @Test
    void repaymentReappearsOnlyAfterAccountChangesAgain() {
        // Илгээгээгүй төлөлт.
        insertAccount("R-PENDING", "A", "500", NOW.minusDays(60), NOW.minusDays(9));
        // Илгээснээс хойш өөрчлөгдөөгүй.
        insertAccount("R-SENT", "A", "500", NOW.minusDays(60), NOW.minusDays(9));
        saveLog("R-SENT", "REPAYMENT", true, NOW.minusDays(8), NOW.minusDays(9));
        // Илгээсний дараа шинэ төлөлт орсон.
        insertAccount("R-AGAIN", "A", "400", NOW.minusDays(60), NOW.minusDays(2));
        saveLog("R-AGAIN", "REPAYMENT", true, NOW.minusDays(8), NOW.minusDays(9));
        // Payload угсарсны дараа, илгээж дуусахаас өмнө (UPLOADEDON-оос өмнө) төлөлт орсон: алдагдах ёсгүй.
        insertAccount("R-RACE", "A", "400", NOW.minusDays(60), NOW.minusDays(8).minusMinutes(1));
        saveLog("R-RACE", "REPAYMENT", true, NOW.minusDays(8), NOW.minusDays(9));
        // ACCOUNTMODIFIEDON хоосон хуучин бүртгэл: UPLOADEDON-оор харьцуулна.
        insertAccount("R-LEGACY", "A", "500", NOW.minusDays(60), NOW.minusDays(9));
        saveLog("R-LEGACY", "REPAYMENT", true, NOW.minusDays(8), null);
        // Зээл олгосон үеийн анхны бичилт (modifiedOn = createdOn) төлөлт биш.
        insertAccount("R-FRESH", "A", "500", NOW.minusDays(3), NOW.minusDays(3));

        assertThat(ids(accounts.findPendingRepayments(SINCE, "A")))
                .containsExactlyInAnyOrder("R-PENDING", "R-AGAIN", "R-RACE");
    }

    @Test
    void closureAlreadyReportedByAFullUploadIsNotListedAgain() {
        // Нээгээд хаасан зээлийг хаагдсаны дараа NEW_LOAN-оор бүтнээр нь (хаагдсан төлөвтэй) илгээсэн.
        insertAccount("C-IN-NEW", "C", "0", NOW.minusDays(20), NOW.minusDays(8));
        saveLog("C-IN-NEW", "NEW_LOAN", true, NOW.minusDays(7), NOW.minusDays(8));
        // NEW_LOAN нь хаагдахаас өмнө илгээгдсэн: хаалт мэдэгдээгүй.
        insertAccount("C-AFTER-NEW", "C", "0", NOW.minusDays(20), NOW.minusDays(8));
        saveLog("C-AFTER-NEW", "NEW_LOAN", true, NOW.minusDays(19), NOW.minusDays(20));

        assertThat(ids(accounts.findPendingClosedLoans(SINCE, "C", "CLOSED_LOAN"))).containsExactly("C-AFTER-NEW");
    }

    /** Banker зээл хаахдаа STATUSDATE-ийг л бичдэг: MODIFIEDON хуучин хэвээр, NEW_LOAN-ий үеийнхтэй ижил. */
    @Test
    void closureIsListedWhenBankerDidNotTouchModifiedOn() {
        insertAccount("C-UNTOUCHED", "C", "0", NOW.minusDays(60), NOW.minusDays(50));
        insertAccount("C-SENT-OPEN", "C", "0", NOW.minusDays(60), NOW.minusDays(20));
        insertAccount("C-SENT-ZERO", "C", "0", NOW.minusDays(60), NOW.minusDays(20));
        jdbc.update("UPDATE TBACCOUNTS SET STATUSDATE = ?", NOW.minusDays(3));
        for (String[] row : new String[][] { { "C-SENT-OPEN", "500" }, { "C-SENT-ZERO", "0" } }) {
            logs.save(SainUploadLog.builder().accountId(row[0]).clientId("00150").changeType("NEW_LOAN").success(true)
                    .uploadedOn(NOW.minusDays(10)).accountModifiedOn(NOW.minusDays(20))
                    .accountBalance(new BigDecimal(row[1])).build());
        }

        assertThat(ids(accounts.findPendingClosedLoans(SINCE, "C", "CLOSED_LOAN")))
                .containsExactlyInAnyOrder("C-UNTOUCHED", "C-SENT-OPEN");
    }

    @Test
    void repaymentAlreadyReportedByAFullUploadIsNotListedAgain() {
        insertAccount("R-IN-NEW", "A", "400", NOW.minusDays(20), NOW.minusDays(8));
        saveLog("R-IN-NEW", "NEW_LOAN", true, NOW.minusDays(7), NOW.minusDays(8));
        insertAccount("R-AFTER-NEW", "A", "400", NOW.minusDays(20), NOW.minusDays(8));
        saveLog("R-AFTER-NEW", "NEW_LOAN", true, NOW.minusDays(19), NOW.minusDays(20));

        assertThat(ids(accounts.findPendingRepayments(SINCE, "A"))).containsExactly("R-AFTER-NEW");
    }

    @Test
    void registeredClientsAreThoseWithASuccessfulUpload() {
        saveLog("A-1", "NEW_LOAN", true, NOW.minusDays(3), null);
        logs.save(SainUploadLog.builder().accountId("A-2").clientId("00151").changeType("NEW_LOAN")
                .success(false).uploadedOn(NOW.minusDays(3)).build());

        assertThat(logs.findRegisteredClientIds(List.of("00150", "00151", "00152"))).containsExactly("00150");
    }

    @Test
    void storesTheBalanceSentWithEachUpload() {
        logs.save(SainUploadLog.builder().accountId("A-1").clientId("00150").changeType("REPAYMENT")
                .success(true).uploadedOn(NOW).accountBalance(new BigDecimal("600000.50")).build());
        saveLog("A-1", "REPAYMENT", false, NOW.plusMinutes(1), null);

        assertThat(logs.findBySuccessTrueAndAccountIdIn(List.of("A-1"))).singleElement()
                .satisfies(log -> assertThat(log.getAccountBalance()).isEqualByComparingTo("600000.50"));
    }

    @Test
    void firstUploadedOnCountsFailedAttemptsToo() {
        assertThat(logs.findFirstUploadedOn()).isNull();

        saveLog("X", "NEW_LOAN", true, NOW.minusDays(3), null);
        saveLog("Y", "NEW_LOAN", false, NOW.minusDays(7), null);

        assertThat(logs.findFirstUploadedOn()).isEqualTo(NOW.minusDays(7));
    }

    /** TBACCOUNTS нь Banker-ийн хүснэгт (@Immutable): entity-г өөрчилж хадгалсан ч санд бичигдэхгүй. */
    @Test
    void bankerAccountChangesAreNeverWritten() {
        insertAccount("I-1", "A", "500", NOW.minusDays(1), NOW.minusDays(1));
        Account account = accounts.findById("I-1").orElseThrow();
        account.setBalance(new BigDecimal("1"));
        account.setAccountStatus("C");

        accounts.saveAndFlush(account);
        entityManager.clear();

        assertThat(jdbc.queryForObject("SELECT BALANCE FROM TBACCOUNTS WHERE ACCOUNTID = 'I-1'", BigDecimal.class))
                .isEqualByComparingTo("500");
        assertThat(jdbc.queryForObject("SELECT ACCOUNTSTATUS FROM TBACCOUNTS WHERE ACCOUNTID = 'I-1'", String.class))
                .isEqualTo("A");
    }

    private static List<String> ids(List<Account> result) {
        return result.stream().map(Account::getAccountId).toList();
    }

    /** Account entity-ийн ID нь IDENTITY гэж тэмдэглэгдсэн тул repository.save биш шууд SQL-ээр оруулна. */
    private void insertAccount(String id, String status, String balance, LocalDateTime createdOn,
            LocalDateTime modifiedOn) {
        jdbc.update("INSERT INTO TBACCOUNTS (ACCOUNTID, CLIENTID, ACCOUNTSTATUS, BALANCE, CREATEDON, MODIFIEDON) "
                + "VALUES (?, ?, ?, ?, ?, ?)", id, "00150", status, new BigDecimal(balance), createdOn, modifiedOn);
    }

    private void saveLog(String accountId, String changeType, boolean success, LocalDateTime uploadedOn,
            LocalDateTime accountModifiedOn) {
        logs.save(SainUploadLog.builder()
                .accountId(accountId)
                .clientId("00150")
                .changeType(changeType)
                .success(success)
                .uploadedOn(uploadedOn)
                .accountModifiedOn(accountModifiedOn)
                .build());
    }
}
