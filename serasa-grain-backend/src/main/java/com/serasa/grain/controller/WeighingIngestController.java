package com.serasa.grain.controller;

import com.serasa.grain.dto.WeighingIngestRequest;
import com.serasa.grain.security.ScaleAuthContext;
import com.serasa.grain.service.WeighingIngestService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;

@RestController
@RequestMapping("/api/v1/weighings")
public class WeighingIngestController {

    public static final String IDEMPOTENCY_KEY_HEADER = "X-Idempotency-Key";

    private final WeighingIngestService weighingIngestService;

    public WeighingIngestController(WeighingIngestService weighingIngestService) {
        this.weighingIngestService = weighingIngestService;
    }

    @PostMapping("/ingest")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void ingest(@Valid @RequestBody WeighingIngestRequest request,
                       @RequestHeader(value = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey) {
        String authenticatedExternalId = ScaleAuthContext.getScaleExternalId();
        if (!request.scaleExternalId().equals(authenticatedExternalId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "ID da balança não corresponde à autenticação");
        }

        BigDecimal weight = weighingIngestService.parseWeight(request.weight());

        if (!weighingIngestService.registerIdempotencyKey(idempotencyKey, ScaleAuthContext.getScaleId())) {
            return;
        }

        weighingIngestService.ingestAsync(
                request.scaleExternalId(),
                request.plate(),
                weight,
                Instant.now()
        );
    }
}
