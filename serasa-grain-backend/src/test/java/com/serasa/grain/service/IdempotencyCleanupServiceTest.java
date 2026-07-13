package com.serasa.grain.service;

import com.serasa.grain.repository.IdempotencyKeyRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class IdempotencyCleanupServiceTest {

    @Mock
    private IdempotencyKeyRepository idempotencyKeyRepository;

    @InjectMocks
    private IdempotencyCleanupService cleanupService;

    @Test
    void cleanupDeletesKeysOlderThan24Hours() {
        Instant before = Instant.now();
        cleanupService.cleanupOldKeys();
        Instant after = Instant.now();

        ArgumentCaptor<Instant> captor = ArgumentCaptor.forClass(Instant.class);
        verify(idempotencyKeyRepository).deleteOlderThan(captor.capture());

        Instant cutoff = captor.getValue();
        Instant expectedMin = before.minus(24, ChronoUnit.HOURS).minusSeconds(2);
        Instant expectedMax = after.minus(24, ChronoUnit.HOURS).plusSeconds(2);
        assertThat(cutoff).isAfter(expectedMin);
        assertThat(cutoff).isBefore(expectedMax);
    }
}
