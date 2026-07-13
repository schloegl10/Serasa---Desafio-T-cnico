package com.serasa.grain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ScaleRequest(
        @NotBlank String externalId,
        @NotNull Long branchId,
        @NotBlank String name
) {
}
