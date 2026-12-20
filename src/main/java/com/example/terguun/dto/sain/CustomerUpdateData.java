package com.example.terguun.dto.sain;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * ЗМС-д аль хэдийн бүртгэлтэй зээлдэгчийн customer_data (action = update). Иргэн, хуулийн этгээд хоёуланд
 * хэрэглэнэ: иргэнийг c_civil_id-аар, хуулийн этгээдийг o_c_regnum-аар таньдаг.
 *
 * xml_to_json_documentation-ийн дагуу update хийхдээ "зөвхөн шинэчлэх шаардлагатай мэдээллийг илгээнэ".
 * Тиймээс хоосон талбар JSON-д огт орохгүй (NON_NULL). CustomerData шиг "-" эсвэл null явуулбал ЗМС дэх
 * нэр, хаяг зэрэг мэдээллийг дарж бичнэ.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CustomerUpdateData {

    public static final String ACTION = "update";

    private String action;

    @JsonProperty("c_civil_id")
    private String civilId;

    @JsonProperty("o_c_regnum")
    private String regnum;

    /**
     * Шинэ зээл бол бүтэн LoanInformation (action = add), бүртгэлтэй зээлийн өөрчлөлт бол LoanUpdate
     * (action = update).
     */
    @JsonProperty("o_c_loan_information")
    private List<Object> loanInformation;
}
