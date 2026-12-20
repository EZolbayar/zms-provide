package com.example.terguun.dto.sain;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Бүртгэлтэй зээлийн o_c_loan_transactions: зөвхөн шинээр нэмэх төлөлтүүд (action = add).
 *
 * Хуваарийг (o_c_loan_schedule) илгээхгүй: аль хэдийн бүртгэгдсэн тул дахин add хийвэл давхардал (DBE1022),
 * төлөлт орсон хуваарийг update хийвэл DBE1034 алдаа өгнө. Хуваарийн төрөл, төлөв өөрчлөгдөөгүй тул тэдгээр
 * ч бас явахгүй.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LoanTransactionsUpdate {

    @JsonProperty("o_c_loan_payment")
    private List<LoanPayment> loanPayment;
}
