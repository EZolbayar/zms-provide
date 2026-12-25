package com.example.terguun.repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.example.terguun.dto.LoanRepayment;

import lombok.RequiredArgsConstructor;

/**
 * Зээлийн бодит эргэн төлөлтийг Banker-ийн гүйлгээнээс уншина (зөвхөн SELECT).
 *
 * Banker өнгөрсөн жилүүдийн гүйлгээг tbTransactions2025 гэх мэт жилийн хүснэгт рүү шилжүүлдэг тул
 * байгаа бүх хүснэгтийг шалгана. Бүлэглэлт нь Banker-ийн rptLoanRepayment тайлантай ижил: нэг төлөлт =
 * нэг өдрийн нэг SerialID, 401 үндсэн, 402 + 403 хүү, 404 нэмэгдүүлсэн хүү.
 */
@Repository
@RequiredArgsConstructor
public class LoanRepaymentRepository {

    private static final Pattern TRANSACTION_TABLE = Pattern.compile("(?i)tbTransactions(\\d{4})?");

    private final JdbcTemplate jdbcTemplate;

    /** since-ээс хойш төлөлт бүртгэгдсэн данснууд. Огноог төлсөн өдрөөр биш, бүртгэсэн цагаар нь шүүнэ. */
    public Set<String> findAccountIdsPaidSince(LocalDateTime since) {
        Set<String> result = new LinkedHashSet<>();
        for (String table : transactionTables()) {
            result.addAll(jdbcTemplate.queryForList("SELECT DISTINCT BAccountID FROM " + table
                    + " WHERE CrDt = 'C' AND NarrationID IN (401, 402, 403, 404) AND BAccountID IS NOT NULL "
                    + "AND COALESCE(CreatedOn, TrxDate) > ?", String.class, Timestamp.valueOf(since)));
        }
        return result;
    }

    /** @param accountIds SQL Server-ийн 2100 параметрийн хязгаараас цөөн байх ёстой. */
    public List<LoanRepayment> findByAccountIdIn(Collection<String> accountIds) {
        if (accountIds.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", Collections.nCopies(accountIds.size(), "?"));
        List<LoanRepayment> result = new ArrayList<>();
        // Хүснэгт бүрийг тусад нь асууна: UNION хийвэл параметрийн тоо хүснэгтийн тоогоор үржинэ.
        for (String table : transactionTables()) {
            result.addAll(jdbcTemplate.query("SELECT BAccountID, TrxDate, MAX(CreatedOn) AS CREATED, "
                    + "SUM(CASE WHEN NarrationID = 401 THEN Amount ELSE 0 END) AS PRINCIPAL, "
                    + "SUM(CASE WHEN NarrationID IN (402, 403) THEN Amount ELSE 0 END) AS INTEREST, "
                    + "SUM(CASE WHEN NarrationID = 404 THEN Amount ELSE 0 END) AS PENALTY "
                    + "FROM " + table + " WHERE CrDt = 'C' AND NarrationID IN (401, 402, 403, 404) "
                    + "AND BAccountID IN (" + placeholders + ") "
                    + "GROUP BY BranchID, BAccountID, TrxDate, SerialID",
                    (rs, row) -> {
                        Timestamp created = rs.getTimestamp("CREATED");
                        return new LoanRepayment(rs.getString("BAccountID"),
                                rs.getTimestamp("TrxDate").toLocalDateTime().toLocalDate(),
                                created == null ? null : created.toLocalDateTime(),
                                rs.getBigDecimal("PRINCIPAL"), rs.getBigDecimal("INTEREST"),
                                rs.getBigDecimal("PENALTY"));
                    }, accountIds.toArray()));
        }
        return result;
    }

    /** Нэр нь баазын өөрийн жагсаалтаас, хатуу загвараар шүүгдсэн тул SQL-д залгахад аюулгүй. */
    private List<String> transactionTables() {
        return jdbcTemplate.queryForList("SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES", String.class).stream()
                .filter(name -> TRANSACTION_TABLE.matcher(name).matches())
                .sorted()
                .toList();
    }
}
