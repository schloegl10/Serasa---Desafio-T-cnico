package com.serasa.grain.dto;

public record ScaleApiKeyResponse(
        Long scaleId,
        String externalId,
        String apiKey
) {
}
