package com.example.terguun.dto.sain;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** /upload-entity рүү илгээх бүрхүүл. Иргэнийхтэй ижил, зөвхөн customer_data нь EntityData. */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class EntityUploadRequest {

    @JsonProperty("patch_number")
    private String patchNumber;

    @JsonProperty("data_provider_regnum")
    private String dataProviderRegnum;

    @JsonProperty("data_provider_branch")
    private String dataProviderBranch;

    /** Шинэ зээлдэгч бол EntityData (add), бүртгэлтэй бол CustomerUpdateData (update). */
    @JsonProperty("customer_data")
    private List<?> customerData;
}
