package com.example.terguun.dto.sain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** ЗМС рүү явах дүнгүүд таслалаас хойш яг 2 оронтой байх ёстой (LIE1008, LIE1024). */
class AmountSerializerTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    @Test
    void amountsAreWrittenAsTextWithTwoDecimals() {
        JsonNode loan = loanJson(LoanInformation.builder()
                .amountLcy(new BigDecimal("2000000.00"))
                .balanceLcy(new BigDecimal("761690.9"))
                .currencyRate(new BigDecimal("1.00"))
                .interestRate(new BigDecimal("55.2"))
                .build());

        assertAmounts(loan);
    }

    /** Browser JSON тоог 2000000, 1 болгож буцаасан ч ЗМС рүү зөв хэлбэрээр явна. */
    @Test
    void amountsStrippedByTheBrowserAreRestored() {
        CustomerData fromBrowser = MAPPER.readValue("""
                {"o_c_loan_information": [{"o_c_loan_amount_lcy": 2000000, "o_c_loan_balance_lcy": 761690.9,
                 "o_c_loan_currency_rate": 1, "o_c_loan_interest_rate": 55.2}]}
                """, CustomerData.class);

        assertAmounts(MAPPER.readTree(MAPPER.writeValueAsString(
                CitizenUploadRequest.builder().customerData(List.of(fromBrowser)).build()))
                .at("/customer_data/0/o_c_loan_information/0"));
    }

    /** Дэлгэц рүү очсон текст дүнг буцааж уншаад дахин бичихэд өөрчлөгдөхгүй. */
    @Test
    void textAmountsSurviveARoundTrip() {
        LoanInformation fromBrowser = MAPPER.readValue("""
                {"o_c_loan_amount_lcy": "2000000.00", "o_c_loan_balance_lcy": "761690.90",
                 "o_c_loan_currency_rate": "1.00", "o_c_loan_interest_rate": "55.20"}
                """, LoanInformation.class);

        assertAmounts(loanJson(fromBrowser));
    }

    @Test
    void missingRateIsStillADash() {
        assertThat(loanJson(new LoanInformation()).get("o_c_loan_currency_rate").asString()).isEqualTo("-");
    }

    private static void assertAmounts(JsonNode loan) {
        assertThat(loan.get("o_c_loan_amount_lcy").asString()).isEqualTo("2000000.00");
        assertThat(loan.get("o_c_loan_amount_lcy").isString()).isTrue();
        assertThat(loan.get("o_c_loan_balance_lcy").asString()).isEqualTo("761690.90");
        assertThat(loan.get("o_c_loan_currency_rate").asString()).isEqualTo("1.00");
        assertThat(loan.get("o_c_loan_interest_rate").asString()).isEqualTo("55.20");
    }

    private static JsonNode loanJson(LoanInformation loan) {
        return MAPPER.readTree(MAPPER.writeValueAsString(loan));
    }
}
