package com.serasa.grain.dto;

import java.time.Instant;

public record ScaleResponse(
        Long id,
        String externalId,
        Long branchId,
        String name,
        boolean active,
        Instant createdAt
) {
}
