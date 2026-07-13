package com.serasa.grain.service;

import com.serasa.grain.config.MarginProperties;
import com.serasa.grain.repository.DockStockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CostAndMarginServiceTest {

    @Mock
    private DockStockRepository dockStockRepository;

    private CostAndMarginService costAndMarginService;

    @BeforeEach
    void setUp() {
        MarginProperties props = new MarginProperties();
        props.setMin(new BigDecimal("0.05"));
        props.setMax(new BigDecimal("0.20"));
        costAndMarginService = new CostAndMarginService(dockStockRepository, props);
    }

    @Test
    void calculateLoadCost() {
        BigDecimal cost = costAndMarginService.calculateLoadCost(
                new BigDecimal("20000"), new BigDecimal("1000"));
        assertThat(cost).isEqualByComparingTo("20000.0000");
    }

    @Test
    void marginIsMaxWhenStockIsZero() {
        when(dockStockRepository.findMaxQuantityByBranchId(1L)).thenReturn(new BigDecimal("100"));
        BigDecimal margin = costAndMarginService.calculateMargin(1L, BigDecimal.ZERO);
        assertThat(margin).isEqualByComparingTo("0.20");
    }

    @Test
    void marginIsMinWhenStockIsMax() {
        when(dockStockRepository.findMaxQuantityByBranchId(1L)).thenReturn(new BigDecimal("100"));
        BigDecimal margin = costAndMarginService.calculateMargin(1L, new BigDecimal("100"));
        assertThat(margin).isEqualByComparingTo("0.05");
    }

    @Test
    void marginIsMidRangeWhenStockIsHalf() {
        when(dockStockRepository.findMaxQuantityByBranchId(1L)).thenReturn(new BigDecimal("100"));
        BigDecimal margin = costAndMarginService.calculateMargin(1L, new BigDecimal("50"));
        assertThat(margin).isEqualByComparingTo("0.1250");
    }

    @Test
    void calculateSalePricePerTon() {
        BigDecimal sale = costAndMarginService.calculateSalePricePerTon(new BigDecimal("1000"), new BigDecimal("0.20"));
        assertThat(sale).isEqualByComparingTo("1200.0000");
    }

    @Test
    void calculateEstimatedRevenue() {
        BigDecimal revenue = costAndMarginService.calculateEstimatedRevenue(
                new BigDecimal("20000"), new BigDecimal("1000"), new BigDecimal("0.10"));
        assertThat(revenue).isEqualByComparingTo("22000.0000");
    }

    @Test
    void marginClampsToMinWhenStockExceedsReferenceMax() {
        when(dockStockRepository.findMaxQuantityByBranchId(1L)).thenReturn(new BigDecimal("100"));
        BigDecimal margin = costAndMarginService.calculateMargin(1L, new BigDecimal("250"));
        assertThat(margin).isEqualByComparingTo("0.05");
    }

    @Test
    void marginIsMaxWhenReferenceMaxIsZero() {
        when(dockStockRepository.findMaxQuantityByBranchId(1L)).thenReturn(BigDecimal.ZERO);
        BigDecimal margin = costAndMarginService.calculateMargin(1L, new BigDecimal("50"));
        assertThat(margin).isEqualByComparingTo("0.20");
    }
}
