package com.serasa.grain.service;

import com.serasa.grain.domain.Branch;
import com.serasa.grain.domain.DockStock;
import com.serasa.grain.domain.GrainType;
import com.serasa.grain.dto.DockStockRequest;
import com.serasa.grain.repository.DockStockRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DockStockServiceTest {

    @Mock
    private DockStockRepository dockStockRepository;
    @Mock
    private BranchService branchService;
    @Mock
    private GrainTypeService grainTypeService;
    @Mock
    private CostAndMarginService costAndMarginService;

    @InjectMocks
    private DockStockService dockStockService;

    @Test
    void upsertCreatesNewStock() {
        Branch branch = new Branch();
        branch.setId(1L);
        GrainType grainType = new GrainType();
        grainType.setId(2L);
        grainType.setName("Soja");

        DockStock saved = new DockStock();
        saved.setId(1L);
        saved.setBranch(branch);
        saved.setGrainType(grainType);
        saved.setQuantityTons(new BigDecimal("50"));

        when(branchService.getEntity(1L)).thenReturn(branch);
        when(grainTypeService.getEntity(2L)).thenReturn(grainType);
        when(dockStockRepository.findByBranchIdAndGrainTypeId(1L, 2L)).thenReturn(Optional.empty());
        when(dockStockRepository.save(any())).thenReturn(saved);
        when(costAndMarginService.calculateMargin(1L, new BigDecimal("50"))).thenReturn(new BigDecimal("0.10"));

        var response = dockStockService.upsert(1L, new DockStockRequest(2L, new BigDecimal("50")));

        assertThat(response.quantityTons()).isEqualByComparingTo("50");
        assertThat(response.currentMargin()).isEqualByComparingTo("0.10");
    }

    @Test
    void addQuantityIncrementsExistingStock() {
        Branch branch = new Branch();
        branch.setId(1L);
        GrainType grainType = new GrainType();
        grainType.setId(2L);

        DockStock existing = new DockStock();
        existing.setBranch(branch);
        existing.setGrainType(grainType);
        existing.setQuantityTons(new BigDecimal("10"));

        when(branchService.getEntity(1L)).thenReturn(branch);
        when(grainTypeService.getEntity(2L)).thenReturn(grainType);
        when(dockStockRepository.findByBranchIdAndGrainTypeId(1L, 2L)).thenReturn(Optional.of(existing));

        dockStockService.addQuantity(1L, 2L, new BigDecimal("5.5"));

        assertThat(existing.getQuantityTons()).isEqualByComparingTo("15.5");
        verify(dockStockRepository).save(existing);
    }
}
