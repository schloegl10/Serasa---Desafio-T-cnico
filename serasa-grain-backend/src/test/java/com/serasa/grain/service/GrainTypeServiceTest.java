package com.serasa.grain.service;

import com.serasa.grain.domain.GrainType;
import com.serasa.grain.dto.GrainTypeRequest;
import com.serasa.grain.exception.BusinessException;
import com.serasa.grain.exception.ResourceNotFoundException;
import com.serasa.grain.repository.GrainTypeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GrainTypeServiceTest {

    @Mock
    private GrainTypeRepository grainTypeRepository;

    @InjectMocks
    private GrainTypeService grainTypeService;

    @Test
    void createValidGrainType() {
        GrainType saved = new GrainType();
        saved.setId(1L);
        saved.setName("Soja");
        saved.setPurchasePricePerTon(new BigDecimal("1500"));
        when(grainTypeRepository.findByName("Soja")).thenReturn(Optional.empty());
        when(grainTypeRepository.save(any())).thenReturn(saved);

        var response = grainTypeService.create(new GrainTypeRequest("Soja", new BigDecimal("1500")));

        assertThat(response.name()).isEqualTo("Soja");
        assertThat(response.purchasePricePerTon()).isEqualByComparingTo("1500");
    }

    @Test
    void rejectDuplicateGrainTypeName() {
        when(grainTypeRepository.findByName("Milho")).thenReturn(Optional.of(new GrainType()));

        assertThatThrownBy(() -> grainTypeService.create(new GrainTypeRequest("Milho", new BigDecimal("1000"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("já cadastrado");
    }

    @Test
    void findByIdNotFound() {
        when(grainTypeRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> grainTypeService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteExistingGrainType() {
        when(grainTypeRepository.existsById(1L)).thenReturn(true);

        grainTypeService.delete(1L);

        verify(grainTypeRepository).deleteById(1L);
    }
}
