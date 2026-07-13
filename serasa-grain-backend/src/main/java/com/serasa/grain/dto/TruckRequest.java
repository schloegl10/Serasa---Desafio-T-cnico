package com.serasa.grain.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record TruckRequest(
        @NotBlank String plate,
        @NotNull @DecimalMin("0") BigDecimal tareWeightKg
) {
}
