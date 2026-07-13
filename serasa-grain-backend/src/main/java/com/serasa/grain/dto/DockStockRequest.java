package com.serasa.grain.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record DockStockRequest(
        @NotNull Long grainTypeId,
        @NotNull @DecimalMin("0") BigDecimal quantityTons
) {
}
