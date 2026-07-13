package com.serasa.grain.dto;

import jakarta.validation.constraints.NotNull;

public record TransportTransactionRequest(
        @NotNull Long truckId,
        @NotNull Long grainTypeId,
        @NotNull Long branchId
) {
}
