package com.serasa.grain.service;

import com.serasa.grain.domain.IdempotencyKey;
import com.serasa.grain.domain.Scale;
import com.serasa.grain.repository.IdempotencyKeyRepository;
import com.serasa.grain.service.stabilization.WeightStabilizationEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WeighingIngestServiceIdempotencyTest {

    @Mock
    private WeightStabilizationEngine stabilizationEngine;
    @Mock
    private IdempotencyKeyRepository idempotencyKeyRepository;
    @Mock
    private ScaleService scaleService;

    @InjectMocks
    private WeighingIngestService service;

    @Test
    void blankIdempotencyKeyAlwaysAccepted() {
        assertThat(service.registerIdempotencyKey(null, 1L)).isTrue();
        assertThat(service.registerIdempotencyKey("  ", 1L)).isTrue();
        verify(idempotencyKeyRepository, never()).save(any());
    }

    @Test
    void duplicateIdempotencyKeyRejected() {
        when(idempotencyKeyRepository.findByIdempotencyKeyAndScaleId("key-1", 1L))
                .thenReturn(Optional.of(new IdempotencyKey()));

        assertThat(service.registerIdempotencyKey("key-1", 1L)).isFalse();
        verify(idempotencyKeyRepository, never()).save(any());
    }

    @Test
    void newIdempotencyKeyRegistered() {
        Scale scale = new Scale();
        scale.setId(1L);
        when(idempotencyKeyRepository.findByIdempotencyKeyAndScaleId("key-new", 1L)).thenReturn(Optional.empty());
        when(scaleService.getEntity(1L)).thenReturn(scale);
        when(idempotencyKeyRepository.save(any())).thenReturn(new IdempotencyKey());

        assertThat(service.registerIdempotencyKey("key-new", 1L)).isTrue();
        verify(idempotencyKeyRepository).save(any());
    }

    @Test
    void concurrentDuplicateHandledByConstraint() {
        Scale scale = new Scale();
        scale.setId(1L);
        when(idempotencyKeyRepository.findByIdempotencyKeyAndScaleId("key-race", 1L)).thenReturn(Optional.empty());
        when(scaleService.getEntity(1L)).thenReturn(scale);
        when(idempotencyKeyRepository.save(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThat(service.registerIdempotencyKey("key-race", 1L)).isFalse();
    }
}
