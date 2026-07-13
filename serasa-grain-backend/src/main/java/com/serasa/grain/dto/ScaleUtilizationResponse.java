package com.serasa.grain.dto;

import java.math.BigDecimal;

public record ScaleUtilizationResponse(
        Long scaleId,
        String scaleExternalId,
        long weighingCount,
        BigDecimal totalNetWeightKg,
        BigDecimal avgNetWeightKg
) {
}
