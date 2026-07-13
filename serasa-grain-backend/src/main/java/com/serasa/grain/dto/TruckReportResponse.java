package com.serasa.grain.dto;

import java.math.BigDecimal;

public record TruckReportResponse(
        String plate,
        Long truckId,
        BigDecimal totalNetWeightKg,
        long weighingCount,
        BigDecimal totalLoadCost
) {
}
