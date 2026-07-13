package com.serasa.grain.service;

import com.serasa.grain.repository.IdempotencyKeyRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class IdempotencyCleanupService {

    private final IdempotencyKeyRepository idempotencyKeyRepository;

    public IdempotencyCleanupService(IdempotencyKeyRepository idempotencyKeyRepository) {
        this.idempotencyKeyRepository = idempotencyKeyRepository;
    }

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void cleanupOldKeys() {
        Instant cutoff = Instant.now().minus(24, ChronoUnit.HOURS);
        idempotencyKeyRepository.deleteOlderThan(cutoff);
    }
}
