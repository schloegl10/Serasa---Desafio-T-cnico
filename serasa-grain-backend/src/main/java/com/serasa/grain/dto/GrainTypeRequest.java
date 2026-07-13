package com.serasa.grain.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record GrainTypeRequest(
        @NotBlank String name,
        @NotNull @DecimalMin("0.0001") BigDecimal purchasePricePerTon
) {
}
