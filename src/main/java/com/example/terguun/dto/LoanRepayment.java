package com.example.terguun.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Banker-т бүртгэгдсэн нэг бодит эргэн төлөлт (tbTransactions-ийн нэг SerialID-тай гүйлгээнүүд).
 *
 * @param paidOn    төлсөн өдөр (TrxDate, цаггүй).
 * @param createdOn гүйлгээг бүртгэсэн цаг.
 * @param principal үндсэн зээлийн төлбөр (NarrationID 401).
 * @param interest  хүү: авлагаас (402) болон орлогоос (403).
 * @param penalty   нэмэгдүүлсэн хүү (404).
 */
public record LoanRepayment(String accountId, LocalDate paidOn, LocalDateTime createdOn, BigDecimal principal,
        BigDecimal interest, BigDecimal penalty) {

    /** Төлсөн өдөр, бүртгэсэн цагтайгаа: нэг өдрийн хэд хэдэн төлөлт ЗМС-д давхардахгүй. */
    public LocalDateTime paidAt() {
        return createdOn == null ? paidOn.atStartOfDay() : paidOn.atTime(createdOn.toLocalTime());
    }
}
