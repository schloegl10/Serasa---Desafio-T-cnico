package com.serasa.grain.dto;

import java.time.Instant;

public record BranchResponse(
        Long id,
        String name,
        String city,
        String state,
        Instant createdAt
) {
}
