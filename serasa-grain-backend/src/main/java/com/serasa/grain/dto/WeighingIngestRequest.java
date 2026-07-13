package com.serasa.grain.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public record WeighingIngestRequest(
        @NotBlank @JsonProperty("id") String scaleExternalId,
        @NotBlank String plate,
        @NotBlank String weight
) {
}
