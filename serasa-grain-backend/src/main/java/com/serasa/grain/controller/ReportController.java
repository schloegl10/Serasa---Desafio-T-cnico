package com.serasa.grain.controller;

import com.serasa.grain.dto.DockStockResponse;
import com.serasa.grain.dto.GrainTypeReportResponse;
import com.serasa.grain.dto.ReportSummaryResponse;
import com.serasa.grain.dto.ScaleUtilizationResponse;
import com.serasa.grain.dto.TruckReportResponse;
import com.serasa.grain.dto.WeighingRecordResponse;
import com.serasa.grain.service.DockStockService;
import com.serasa.grain.service.report.ReportService;
import com.serasa.grain.util.CsvReportWriter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportService reportService;
    private final DockStockService dockStockService;

    public ReportController(ReportService reportService, DockStockService dockStockService) {
        this.reportService = reportService;
        this.dockStockService = dockStockService;
    }

    @GetMapping("/summary")
    public ReportSummaryResponse summary(
            @RequestParam Long branchId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return reportService.getSummary(branchId, from, to);
    }

    @GetMapping("/by-grain-type")
    public ResponseEntity<?> byGrainType(
            @RequestParam Long branchId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) String format) {
        List<GrainTypeReportResponse> data = reportService.getByGrainType(branchId, from, to);
        if ("csv".equalsIgnoreCase(format)) {
            return CsvReportWriter.toCsvResponse(
                    data,
                    "por-tipo-grao.csv",
                    new String[]{"idTipoGrao", "nomeTipoGrao", "pesoLiquidoTotalKg", "custoTotalCarga",
                            "receitaEstimada", "lucroEstimado", "quantidadePesagens"},
                    r -> new String[]{
                            String.valueOf(r.grainTypeId()),
                            r.grainTypeName(),
                            r.totalNetWeightKg().toPlainString(),
                            r.totalLoadCost().toPlainString(),
                            r.estimatedRevenue().toPlainString(),
                            r.estimatedProfit().toPlainString(),
                            String.valueOf(r.weighingCount())
                    });
        }
        return ResponseEntity.ok(data);
    }

    @GetMapping("/by-truck")
    public ResponseEntity<?> byTruck(
            @RequestParam Long branchId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "10") int limit,
            @RequestParam(required = false) String format) {
        List<TruckReportResponse> data = reportService.getByTruck(branchId, from, to, limit);
        if ("csv".equalsIgnoreCase(format)) {
            return CsvReportWriter.toCsvResponse(
                    data,
                    "por-caminhao.csv",
                    new String[]{"placa", "idCaminhao", "pesoLiquidoTotalKg", "quantidadePesagens", "custoTotalCarga"},
                    r -> new String[]{
                            r.plate(),
                            r.truckId() != null ? String.valueOf(r.truckId()) : "",
                            r.totalNetWeightKg().toPlainString(),
                            String.valueOf(r.weighingCount()),
                            r.totalLoadCost().toPlainString()
                    });
        }
        return ResponseEntity.ok(data);
    }

    @GetMapping("/scale-utilization")
    public List<ScaleUtilizationResponse> scaleUtilization(
            @RequestParam Long branchId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return reportService.getScaleUtilization(branchId, from, to);
    }

    @GetMapping("/dock-stock")
    public List<DockStockResponse> dockStock(@RequestParam Long branchId) {
        return dockStockService.findByBranch(branchId);
    }

    @GetMapping("/weighings")
    public Page<WeighingRecordResponse> weighings(
            @RequestParam Long branchId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            Pageable pageable) {
        return reportService.getWeighings(branchId, from, to, pageable);
    }
}
