package com.serasa.grain.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record GrainTypeResponse(
        Long id,
        String name,
        BigDecimal purchasePricePerTon,
        Instant createdAt
) {
}
