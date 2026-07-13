package com.serasa.grain.service.report;

import com.serasa.grain.domain.WeighingRecord;
import com.serasa.grain.dto.GrainTypeReportResponse;
import com.serasa.grain.dto.ReportSummaryResponse;
import com.serasa.grain.dto.ScaleUtilizationResponse;
import com.serasa.grain.dto.TruckReportResponse;
import com.serasa.grain.dto.WeighingRecordResponse;
import com.serasa.grain.repository.DockStockRepository;
import com.serasa.grain.repository.WeighingRecordRepository;
import com.serasa.grain.service.BranchService;
import com.serasa.grain.service.CostAndMarginService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

@Service
public class ReportService {

    private final WeighingRecordRepository weighingRecordRepository;
    private final DockStockRepository dockStockRepository;
    private final BranchService branchService;
    private final CostAndMarginService costAndMarginService;

    public ReportService(WeighingRecordRepository weighingRecordRepository,
                         DockStockRepository dockStockRepository,
                         BranchService branchService,
                         CostAndMarginService costAndMarginService) {
        this.weighingRecordRepository = weighingRecordRepository;
        this.dockStockRepository = dockStockRepository;
        this.branchService = branchService;
        this.costAndMarginService = costAndMarginService;
    }

    @Transactional(readOnly = true)
    public ReportSummaryResponse getSummary(Long branchId, Instant from, Instant to) {
        branchService.getEntity(branchId);
        BigDecimal totalNet = weighingRecordRepository.sumNetWeightByBranchAndPeriod(branchId, from, to);
        BigDecimal totalCost = weighingRecordRepository.sumLoadCostByBranchAndPeriod(branchId, from, to);
        long count = weighingRecordRepository.countByBranchAndPeriod(branchId, from, to);

        List<Object[]> byGrain = weighingRecordRepository.aggregateByGrainType(branchId, from, to);
        BigDecimal totalRevenue = BigDecimal.ZERO;
        for (Object[] row : byGrain) {
            BigDecimal netWeight = (BigDecimal) row[2];
            BigDecimal cost = (BigDecimal) row[3];
            Long grainTypeId = (Long) row[0];
            BigDecimal stock = dockStockRepository.findByBranchIdAndGrainTypeId(branchId, grainTypeId)
                    .map(s -> s.getQuantityTons())
                    .orElse(BigDecimal.ZERO);
            BigDecimal margin = costAndMarginService.calculateMargin(branchId, stock);
            BigDecimal purchasePerTon = cost.divide(
                    netWeight.divide(BigDecimal.valueOf(1000), 6, java.math.RoundingMode.HALF_UP),
                    4, java.math.RoundingMode.HALF_UP);
            totalRevenue = totalRevenue.add(
                    costAndMarginService.calculateEstimatedRevenue(netWeight, purchasePerTon, margin));
        }

        BigDecimal profit = totalRevenue.subtract(totalCost);
        return new ReportSummaryResponse(branchId, totalNet, totalCost, totalRevenue, profit, count);
    }

    @Transactional(readOnly = true)
    public List<GrainTypeReportResponse> getByGrainType(Long branchId, Instant from, Instant to) {
        branchService.getEntity(branchId);
        return weighingRecordRepository.aggregateByGrainType(branchId, from, to).stream()
                .map(row -> {
                    Long grainTypeId = (Long) row[0];
                    String name = (String) row[1];
                    BigDecimal netWeight = (BigDecimal) row[2];
                    BigDecimal cost = (BigDecimal) row[3];
                    long count = (Long) row[4];
                    BigDecimal stock = dockStockRepository.findByBranchIdAndGrainTypeId(branchId, grainTypeId)
                            .map(s -> s.getQuantityTons())
                            .orElse(BigDecimal.ZERO);
                    BigDecimal margin = costAndMarginService.calculateMargin(branchId, stock);
                    BigDecimal purchasePerTon = netWeight.compareTo(BigDecimal.ZERO) > 0
                            ? cost.divide(netWeight.divide(BigDecimal.valueOf(1000), 6, java.math.RoundingMode.HALF_UP),
                            4, java.math.RoundingMode.HALF_UP)
                            : BigDecimal.ZERO;
                    BigDecimal revenue = costAndMarginService.calculateEstimatedRevenue(netWeight, purchasePerTon, margin);
                    return new GrainTypeReportResponse(
                            grainTypeId, name, netWeight, cost, revenue, revenue.subtract(cost), count);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<WeighingRecordResponse> getWeighings(Long branchId, Instant from, Instant to, Pageable pageable) {
        branchService.getEntity(branchId);
        return weighingRecordRepository.findByBranchAndPeriod(branchId, from, to, pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public List<TruckReportResponse> getByTruck(Long branchId, Instant from, Instant to, int limit) {
        branchService.getEntity(branchId);
        return weighingRecordRepository.aggregateByTruck(branchId, from, to).stream()
                .limit(limit)
                .map(row -> new TruckReportResponse(
                        (String) row[0],
                        row[1] != null ? (Long) row[1] : null,
                        (BigDecimal) row[2],
                        (Long) row[3],
                        (BigDecimal) row[4]))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ScaleUtilizationResponse> getScaleUtilization(Long branchId, Instant from, Instant to) {
        branchService.getEntity(branchId);
        return weighingRecordRepository.aggregateByScale(branchId, from, to).stream()
                .map(row -> {
                    long count = (Long) row[2];
                    BigDecimal totalNet = (BigDecimal) row[3];
                    BigDecimal avg = count > 0
                            ? totalNet.divide(BigDecimal.valueOf(count), 4, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO;
                    return new ScaleUtilizationResponse(
                            (Long) row[0],
                            (String) row[1],
                            count,
                            totalNet,
                            avg);
                })
                .toList();
    }

    private WeighingRecordResponse toResponse(WeighingRecord record) {
        return new WeighingRecordResponse(
                record.getId(),
                record.getPlate(),
                record.getGrossWeightKg(),
                record.getTareKg(),
                record.getNetWeightKg(),
                record.getWeighedAt(),
                record.getScale().getId(),
                record.getScale().getExternalId(),
                record.getGrainType().getId(),
                record.getGrainType().getName(),
                record.getLoadCost()
        );
    }
}
