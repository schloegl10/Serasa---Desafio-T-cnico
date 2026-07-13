package com.serasa.grain.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record TruckResponse(
        Long id,
        String plate,
        BigDecimal tareWeightKg,
        Instant createdAt
) {
}
