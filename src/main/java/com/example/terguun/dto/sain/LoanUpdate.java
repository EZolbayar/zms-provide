package com.example.terguun.dto.sain;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tools.jackson.databind.annotation.JsonSerialize;

/**
 * ЗМС-д бүртгэлтэй зээлийн өөрчлөлт (o_c_loan_information, action = update). Зээлийг гэрээний дугаараар
 * таньж, зөвхөн бөглөсөн талбарууд илгээгдэнэ (NON_NULL).
 *
 * Зээл хаах үед xml_to_json_documentation-ийн "Зээл хаах" жишээний яг тэр талбаруудыг бөглөнө: бүх
 * үлдэгдэл 0, төлөв, хаасан байдал, төлсөн огноо. Эргэн төлөлтийн үед үлдэгдэл болон шинэ төлөлтүүд.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LoanUpdate {

    public static final String ACTION = "update";

    private String action;

    @JsonProperty("o_c_loan_contractno")
    private String contractNo;

    @JsonProperty("o_c_loan_balance_lcy")
    @JsonSerialize(using = AmountSerializer.class)
    private BigDecimal balanceLcy;

    @JsonProperty("o_c_loan_balance_fcy")
    @JsonSerialize(using = AmountSerializer.class)
    private BigDecimal balanceFcy;

    @JsonProperty("o_c_loan_interest_balance_lcy")
    @JsonSerialize(using = AmountSerializer.class)
    private BigDecimal interestBalanceLcy;

    @JsonProperty("o_c_loan_interest_balance_fcy")
    @JsonSerialize(using = AmountSerializer.class)
    private BigDecimal interestBalanceFcy;

    @JsonProperty("o_c_loan_additional_interest_balance_lcy")
    @JsonSerialize(using = AmountSerializer.class)
    private BigDecimal additionalInterestBalanceLcy;

    @JsonProperty("o_c_loan_additional_interest_balance_fcy")
    @JsonSerialize(using = AmountSerializer.class)
    private BigDecimal additionalInterestBalanceFcy;

    @JsonProperty("o_c_loan_status")
    private String status;

    @JsonProperty("o_c_loan_decide_status")
    private String decideStatus;

    @JsonProperty("o_c_loan_paiddate")
    private LocalDate paidDate;

    @JsonProperty("o_c_loan_transactions")
    private LoanTransactionsUpdate loanTransactions;
}
