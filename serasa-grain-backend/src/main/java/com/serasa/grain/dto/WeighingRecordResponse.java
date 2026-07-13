package com.serasa.grain.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record WeighingRecordResponse(
        Long id,
        String plate,
        BigDecimal grossWeightKg,
        BigDecimal tareKg,
        BigDecimal netWeightKg,
        Instant weighedAt,
        Long scaleId,
        String scaleExternalId,
        Long grainTypeId,
        String grainTypeName,
        BigDecimal loadCost
) {
}
