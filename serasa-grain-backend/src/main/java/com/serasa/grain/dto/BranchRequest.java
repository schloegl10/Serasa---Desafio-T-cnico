package com.serasa.grain.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record BranchRequest(
        @NotBlank String name,
        @NotBlank String city,
        @NotBlank @Size(min = 2, max = 2) String state
) {
}
