package com.serasa.grain.dto;

import java.math.BigDecimal;

public record GrainTypeReportResponse(
        Long grainTypeId,
        String grainTypeName,
        BigDecimal totalNetWeightKg,
        BigDecimal totalLoadCost,
        BigDecimal estimatedRevenue,
        BigDecimal estimatedProfit,
        long weighingCount
) {
}
