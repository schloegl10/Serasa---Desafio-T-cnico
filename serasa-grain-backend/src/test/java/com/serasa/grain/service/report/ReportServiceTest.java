package com.serasa.grain.service.report;

import com.serasa.grain.domain.Branch;
import com.serasa.grain.domain.GrainType;
import com.serasa.grain.domain.Scale;
import com.serasa.grain.domain.WeighingRecord;
import com.serasa.grain.repository.DockStockRepository;
import com.serasa.grain.repository.WeighingRecordRepository;
import com.serasa.grain.service.BranchService;
import com.serasa.grain.service.CostAndMarginService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock
    private WeighingRecordRepository weighingRecordRepository;
    @Mock
    private DockStockRepository dockStockRepository;
    @Mock
    private BranchService branchService;
    @Mock
    private CostAndMarginService costAndMarginService;

    @InjectMocks
    private ReportService reportService;

    private final Instant from = Instant.parse("2026-01-01T00:00:00Z");
    private final Instant to = Instant.parse("2026-12-31T23:59:59Z");

    @Test
    void summaryCalculatesProfitAsRevenueMinusCost() {
        Branch branch = new Branch();
        branch.setId(1L);
        when(branchService.getEntity(1L)).thenReturn(branch);
        when(weighingRecordRepository.sumNetWeightByBranchAndPeriod(1L, from, to))
                .thenReturn(new BigDecimal("20000"));
        when(weighingRecordRepository.sumLoadCostByBranchAndPeriod(1L, from, to))
                .thenReturn(new BigDecimal("30000"));
        when(weighingRecordRepository.countByBranchAndPeriod(1L, from, to)).thenReturn(2L);

        Object[] row = new Object[]{1L, "Soja", new BigDecimal("20000"), new BigDecimal("30000"), 2L};
        when(weighingRecordRepository.aggregateByGrainType(1L, from, to))
                .thenReturn(List.<Object[]>of(row));
        when(dockStockRepository.findByBranchIdAndGrainTypeId(1L, 1L)).thenReturn(Optional.empty());
        when(costAndMarginService.calculateMargin(1L, BigDecimal.ZERO)).thenReturn(new BigDecimal("0.20"));
        when(costAndMarginService.calculateEstimatedRevenue(any(), any(), any()))
                .thenReturn(new BigDecimal("36000"));

        var summary = reportService.getSummary(1L, from, to);

        assertThat(summary.totalNetWeightKg()).isEqualByComparingTo("20000");
        assertThat(summary.totalLoadCost()).isEqualByComparingTo("30000");
        assertThat(summary.totalEstimatedRevenue()).isEqualByComparingTo("36000");
        assertThat(summary.totalEstimatedProfit()).isEqualByComparingTo("6000");
        assertThat(summary.weighingCount()).isEqualTo(2);
    }

    @Test
    void byGrainTypeReturnsAggregatedData() {
        Branch branch = new Branch();
        branch.setId(1L);
        when(branchService.getEntity(1L)).thenReturn(branch);

        Object[] row = new Object[]{1L, "Soja", new BigDecimal("10000"), new BigDecimal("15000"), 1L};
        when(weighingRecordRepository.aggregateByGrainType(1L, from, to))
                .thenReturn(List.<Object[]>of(row));
        when(dockStockRepository.findByBranchIdAndGrainTypeId(1L, 1L)).thenReturn(Optional.empty());
        when(costAndMarginService.calculateMargin(1L, BigDecimal.ZERO)).thenReturn(new BigDecimal("0.20"));
        when(costAndMarginService.calculateEstimatedRevenue(any(), any(), any()))
                .thenReturn(new BigDecimal("18000"));

        var reports = reportService.getByGrainType(1L, from, to);

        assertThat(reports).hasSize(1);
        assertThat(reports.getFirst().grainTypeName()).isEqualTo("Soja");
        assertThat(reports.getFirst().estimatedProfit()).isEqualByComparingTo("3000");
    }

    @Test
    void weighingsReturnsPaginatedRecords() {
        Branch branch = new Branch();
        branch.setId(1L);
        when(branchService.getEntity(1L)).thenReturn(branch);

        WeighingRecord record = buildWeighingRecord();
        when(weighingRecordRepository.findByBranchAndPeriod(eq(1L), eq(from), eq(to), any()))
                .thenReturn(new PageImpl<>(List.of(record)));

        var page = reportService.getWeighings(1L, from, to, PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().getFirst().plate()).isEqualTo("ABC1D23");
        assertThat(page.getContent().getFirst().scaleExternalId()).isEqualTo("scale-01");
    }

    @Test
    void byTruckReturnsRankingOrderedByVolume() {
        Branch branch = new Branch();
        branch.setId(1L);
        when(branchService.getEntity(1L)).thenReturn(branch);

        Object[] truck1 = new Object[]{"ABC1D23", 1L, new BigDecimal("30000"), 2L, new BigDecimal("45000")};
        Object[] truck2 = new Object[]{"XYZ9K88", 2L, new BigDecimal("20000"), 1L, new BigDecimal("30000")};
        when(weighingRecordRepository.aggregateByTruck(1L, from, to))
                .thenReturn(List.<Object[]>of(truck1, truck2));

        var reports = reportService.getByTruck(1L, from, to, 10);

        assertThat(reports).hasSize(2);
        assertThat(reports.getFirst().plate()).isEqualTo("ABC1D23");
        assertThat(reports.getFirst().totalNetWeightKg()).isEqualByComparingTo("30000");
    }

    @Test
    void scaleUtilizationReturnsMetricsPerScale() {
        Branch branch = new Branch();
        branch.setId(1L);
        when(branchService.getEntity(1L)).thenReturn(branch);

        Object[] scale1 = new Object[]{1L, "scale-01", 5L, new BigDecimal("110000")};
        when(weighingRecordRepository.aggregateByScale(1L, from, to))
                .thenReturn(List.<Object[]>of(scale1));

        var reports = reportService.getScaleUtilization(1L, from, to);

        assertThat(reports).hasSize(1);
        assertThat(reports.getFirst().scaleExternalId()).isEqualTo("scale-01");
        assertThat(reports.getFirst().weighingCount()).isEqualTo(5);
        assertThat(reports.getFirst().avgNetWeightKg()).isEqualByComparingTo("22000");
    }

    private WeighingRecord buildWeighingRecord() {
        Branch branch = new Branch();
        branch.setId(1L);

        Scale scale = new Scale();
        scale.setId(1L);
        scale.setExternalId("scale-01");
        scale.setBranch(branch);

        GrainType grainType = new GrainType();
        grainType.setId(1L);
        grainType.setName("Soja");

        WeighingRecord record = new WeighingRecord();
        record.setId(1L);
        record.setPlate("ABC1D23");
        record.setGrossWeightKg(new BigDecimal("30000"));
        record.setTareKg(new BigDecimal("8000"));
        record.setNetWeightKg(new BigDecimal("22000"));
        record.setWeighedAt(Instant.now());
        record.setScale(scale);
        record.setGrainType(grainType);
        record.setLoadCost(new BigDecimal("33000"));
        return record;
    }
}
