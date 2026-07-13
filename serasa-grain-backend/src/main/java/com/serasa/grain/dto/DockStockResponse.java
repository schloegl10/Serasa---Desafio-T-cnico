package com.serasa.grain.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record DockStockResponse(
        Long id,
        Long branchId,
        Long grainTypeId,
        String grainTypeName,
        BigDecimal quantityTons,
        BigDecimal currentMargin,
        Instant updatedAt
) {
}
