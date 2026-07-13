package com.serasa.grain.service;

import com.serasa.grain.domain.Branch;
import com.serasa.grain.domain.Scale;
import com.serasa.grain.dto.ScaleRequest;
import com.serasa.grain.exception.BusinessException;
import com.serasa.grain.repository.ScaleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScaleServiceTest {

    @Mock
    private ScaleRepository scaleRepository;
    @Mock
    private BranchService branchService;
    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private ScaleService scaleService;

    @Test
    void createScaleReturnsApiKey() {
        Branch branch = new Branch();
        branch.setId(1L);
        Scale saved = new Scale();
        saved.setId(10L);
        saved.setExternalId("scale-01");

        when(scaleRepository.findByExternalId("scale-01")).thenReturn(Optional.empty());
        when(branchService.getEntity(1L)).thenReturn(branch);
        when(passwordEncoder.encode(any())).thenReturn("hashed-key");
        when(scaleRepository.save(any())).thenReturn(saved);

        var response = scaleService.create(new ScaleRequest("scale-01", 1L, "Balança 1"));

        assertThat(response.externalId()).isEqualTo("scale-01");
        assertThat(response.apiKey()).isNotBlank();
    }

    @Test
    void rejectDuplicateScaleExternalId() {
        when(scaleRepository.findByExternalId("scale-01")).thenReturn(Optional.of(new Scale()));

        assertThatThrownBy(() -> scaleService.create(new ScaleRequest("scale-01", 1L, "Balança")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void authenticateValidApiKey() {
        Scale scale = new Scale();
        scale.setId(1L);
        scale.setApiKeyHash("hash");
        scale.setActive(true);

        when(scaleRepository.findByActiveTrue()).thenReturn(List.of(scale));
        when(passwordEncoder.matches("valid-key", "hash")).thenReturn(true);

        Scale authenticated = scaleService.authenticate("valid-key");

        assertThat(authenticated.getId()).isEqualTo(1L);
    }

    @Test
    void rejectInvalidApiKey() {
        Scale scale = new Scale();
        scale.setApiKeyHash("hash");
        when(scaleRepository.findByActiveTrue()).thenReturn(List.of(scale));
        when(passwordEncoder.matches(eq("wrong"), eq("hash"))).thenReturn(false);

        assertThatThrownBy(() -> scaleService.authenticate("wrong"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("não autorizada");
    }

    @Test
    void rotateApiKeyChangesHash() {
        Scale scale = new Scale();
        scale.setId(5L);
        scale.setExternalId("scale-01");
        scale.setApiKeyHash("old-hash");

        when(scaleRepository.findById(5L)).thenReturn(Optional.of(scale));
        when(passwordEncoder.encode(any())).thenReturn("new-hash");

        var response = scaleService.rotateApiKey(5L);

        assertThat(response.apiKey()).isNotBlank();
        assertThat(scale.getApiKeyHash()).isEqualTo("new-hash");
        assertThat(response.externalId()).isEqualTo("scale-01");
    }

    @Test
    void authenticateIgnoresInactiveScales() {
        when(scaleRepository.findByActiveTrue()).thenReturn(List.of());

        assertThatThrownBy(() -> scaleService.authenticate("any-key"))
                .isInstanceOf(BusinessException.class);
    }
}
