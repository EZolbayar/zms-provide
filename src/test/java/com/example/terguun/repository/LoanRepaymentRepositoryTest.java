package com.example.terguun.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import com.example.terguun.dto.LoanRepayment;

/** Banker-ийн гүйлгээнээс төлөлт унших: жилийн архив, 401-404 ангилал, SerialID-аар бүлэглэх. */
class LoanRepaymentRepositoryTest {

    private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:repayments;MODE=MSSQLServer;DB_CLOSE_DELAY=-1", "sa", ""));
    private final LoanRepaymentRepository repository = new LoanRepaymentRepository(jdbc);

    @BeforeEach
    void setUp() {
        jdbc.execute("DROP ALL OBJECTS");
        // tbTransactionsBackup нь жилийн архив биш тул уншигдах ёсгүй.
        for (String table : List.of("tbTransactions", "tbTransactions2025", "tbTransactionsBackup")) {
            jdbc.execute("CREATE TABLE " + table + " (BranchID VARCHAR(4), SerialID VARCHAR(9), TrxDate TIMESTAMP, "
                    + "BAccountID VARCHAR(15), CrDt CHAR(1), NarrationID INT, Amount DECIMAL(19,4), CreatedOn TIMESTAMP)");
        }
    }

    @Test
    void groupsLedgerLinesIntoPaymentsAcrossYearlyTables() {
        insert("tbTransactions2025", "00001", "2025-12-10", "L1", "C", 401, 100);
        insert("tbTransactions", "00007", "2026-01-10", "L1", "C", 401, 80);
        insert("tbTransactions", "00007", "2026-01-10", "L1", "C", 402, 5);
        insert("tbTransactions", "00007", "2026-01-10", "L1", "C", 403, 15);
        insert("tbTransactions", "00007", "2026-01-10", "L1", "C", 404, 2);
        insert("tbTransactions", "00008", "2026-01-10", "L1", "C", 403, 9);
        // Төлөлт биш: зээл олголт, өөр данс, архив биш хүснэгт.
        insert("tbTransactions", "00001", "2026-01-01", "L1", "D", 500, 1000);
        insert("tbTransactions", "00009", "2026-01-10", "L2", "C", 401, 70);
        insert("tbTransactionsBackup", "00001", "2024-01-10", "L1", "C", 401, 999);

        List<LoanRepayment> payments = repository.findByAccountIdIn(List.of("L1"));

        assertThat(payments).extracting(payment -> payment.paidOn() + " " + payment.principal().intValue() + "/"
                + payment.interest().intValue() + "/" + payment.penalty().intValue())
                .containsExactlyInAnyOrder("2025-12-10 100/0/0", "2026-01-10 80/20/2", "2026-01-10 0/9/0");
        assertThat(payments).allSatisfy(payment -> assertThat(payment.paidAt())
                .isEqualTo(LocalDateTime.of(payment.paidOn(), LocalDate.EPOCH.atTime(14, 30).toLocalTime())));
    }

    @Test
    void findsAccountsByWhenThePaymentWasEntered() {
        insert("tbTransactions2025", "00001", "2025-12-30", "L1", "C", 401, 100);
        insert("tbTransactions", "00002", "2026-01-10", "L2", "C", 403, 5);
        insert("tbTransactions", "00003", "2026-01-10", "L3", "D", 500, 1000);
        insert("tbTransactions", "00004", "2025-12-01", "L4", "C", 401, 100);

        assertThat(repository.findAccountIdsPaidSince(LocalDateTime.of(2025, 12, 30, 12, 0)))
                .containsExactlyInAnyOrder("L1", "L2");
    }

    private void insert(String table, String serial, String date, String account, String crDt, int narration,
            int amount) {
        jdbc.update("INSERT INTO " + table + " VALUES ('0001', ?, ?, ?, ?, ?, ?, ?)", serial, date + " 00:00:00",
                account, crDt, narration, amount, date + " 14:30:00");
    }
}
