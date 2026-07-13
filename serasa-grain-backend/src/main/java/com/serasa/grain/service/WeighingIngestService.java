package com.serasa.grain.service;

import com.serasa.grain.domain.IdempotencyKey;
import com.serasa.grain.domain.Scale;
import com.serasa.grain.repository.IdempotencyKeyRepository;
import com.serasa.grain.service.stabilization.WeightStabilizationEngine;
import jakarta.annotation.PreDestroy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@Service
public class WeighingIngestService {

    private final WeightStabilizationEngine stabilizationEngine;
    private final IdempotencyKeyRepository idempotencyKeyRepository;
    private final ScaleService scaleService;
    /**
     * Uma fila single-thread por balança preserva a ordem das leituras
     * (necessário para a janela deslizante estabilizar corretamente).
     */
    private final Map<String, ExecutorService> scaleExecutors = new ConcurrentHashMap<>();

    public WeighingIngestService(WeightStabilizationEngine stabilizationEngine,
                                 IdempotencyKeyRepository idempotencyKeyRepository,
                                 ScaleService scaleService) {
        this.stabilizationEngine = stabilizationEngine;
        this.idempotencyKeyRepository = idempotencyKeyRepository;
        this.scaleService = scaleService;
    }

    @Transactional
    public boolean registerIdempotencyKey(String idempotencyKey, Long scaleId) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return true;
        }
        if (idempotencyKeyRepository.findByIdempotencyKeyAndScaleId(idempotencyKey, scaleId).isPresent()) {
            return false;
        }
        Scale scale = scaleService.getEntity(scaleId);
        IdempotencyKey key = new IdempotencyKey();
        key.setIdempotencyKey(idempotencyKey);
        key.setScale(scale);
        try {
            idempotencyKeyRepository.save(key);
            return true;
        } catch (DataIntegrityViolationException ex) {
            return false;
        }
    }

    public void ingestAsync(String scaleExternalId, String plate, BigDecimal weight, Instant receivedAt) {
        scaleExecutors
                .computeIfAbsent(scaleExternalId, this::createScaleExecutor)
                .execute(() -> stabilizationEngine.processReading(scaleExternalId, plate, weight, receivedAt));
    }

    private ExecutorService createScaleExecutor(String scaleExternalId) {
        return Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "weighing-" + scaleExternalId);
            thread.setDaemon(true);
            return thread;
        });
    }

    public BigDecimal parseWeight(String weight) {
        try {
            BigDecimal value = new BigDecimal(weight.trim().replace(",", "."));
            if (value.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("Peso não pode ser negativo");
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Peso inválido: " + weight);
        }
    }

    @PreDestroy
    void shutdownScaleExecutors() {
        for (ExecutorService executor : scaleExecutors.values()) {
            executor.shutdown();
            try {
                if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException ex) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }
}
