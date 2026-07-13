package com.serasa.grain.dto;

import java.math.BigDecimal;

public record ReportSummaryResponse(
        Long branchId,
        BigDecimal totalNetWeightKg,
        BigDecimal totalLoadCost,
        BigDecimal totalEstimatedRevenue,
        BigDecimal totalEstimatedProfit,
        long weighingCount
) {
}
