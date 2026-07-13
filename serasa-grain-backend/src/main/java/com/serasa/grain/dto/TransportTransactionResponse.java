package com.serasa.grain.dto;

import com.serasa.grain.domain.TransactionStatus;

import java.time.Instant;

public record TransportTransactionResponse(
        Long id,
        Long truckId,
        String plate,
        Long grainTypeId,
        String grainTypeName,
        Long branchId,
        TransactionStatus status,
        Instant startedAt,
        Instant completedAt
) {
}
