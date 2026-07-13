package com.serasa.grain.service;

import com.serasa.grain.domain.Branch;
import com.serasa.grain.domain.DockStock;
import com.serasa.grain.domain.GrainType;
import com.serasa.grain.dto.DockStockRequest;
import com.serasa.grain.dto.DockStockResponse;
import com.serasa.grain.repository.DockStockRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class DockStockService {

    private final DockStockRepository dockStockRepository;
    private final BranchService branchService;
    private final GrainTypeService grainTypeService;
    private final CostAndMarginService costAndMarginService;

    public DockStockService(DockStockRepository dockStockRepository,
                            BranchService branchService,
                            GrainTypeService grainTypeService,
                            CostAndMarginService costAndMarginService) {
        this.dockStockRepository = dockStockRepository;
        this.branchService = branchService;
        this.grainTypeService = grainTypeService;
        this.costAndMarginService = costAndMarginService;
    }

    @Transactional(readOnly = true)
    public List<DockStockResponse> findByBranch(Long branchId) {
        branchService.getEntity(branchId);
        return dockStockRepository.findByBranchId(branchId).stream()
                .map(stock -> toResponse(stock, branchId))
                .toList();
    }

    @Transactional
    public DockStockResponse upsert(Long branchId, DockStockRequest request) {
        Branch branch = branchService.getEntity(branchId);
        GrainType grainType = grainTypeService.getEntity(request.grainTypeId());
        DockStock stock = dockStockRepository
                .findByBranchIdAndGrainTypeId(branchId, request.grainTypeId())
                .orElseGet(() -> {
                    DockStock newStock = new DockStock();
                    newStock.setBranch(branch);
                    newStock.setGrainType(grainType);
                    return newStock;
                });
        stock.setQuantityTons(request.quantityTons());
        return toResponse(dockStockRepository.save(stock), branchId);
    }

    @Transactional
    public void addQuantity(Long branchId, Long grainTypeId, BigDecimal tonsToAdd) {
        Branch branch = branchService.getEntity(branchId);
        GrainType grainType = grainTypeService.getEntity(grainTypeId);
        DockStock stock = dockStockRepository
                .findByBranchIdAndGrainTypeId(branchId, grainTypeId)
                .orElseGet(() -> {
                    DockStock newStock = new DockStock();
                    newStock.setBranch(branch);
                    newStock.setGrainType(grainType);
                    newStock.setQuantityTons(BigDecimal.ZERO);
                    return newStock;
                });
        stock.setQuantityTons(stock.getQuantityTons().add(tonsToAdd));
        dockStockRepository.save(stock);
    }

    private DockStockResponse toResponse(DockStock stock, Long branchId) {
        BigDecimal margin = costAndMarginService.calculateMargin(branchId, stock.getQuantityTons());
        return new DockStockResponse(
                stock.getId(),
                branchId,
                stock.getGrainType().getId(),
                stock.getGrainType().getName(),
                stock.getQuantityTons(),
                margin,
                stock.getUpdatedAt()
        );
    }
}
