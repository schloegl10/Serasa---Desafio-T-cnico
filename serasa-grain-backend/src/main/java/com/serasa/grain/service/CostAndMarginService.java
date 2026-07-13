package com.serasa.grain.service;

import com.serasa.grain.config.MarginProperties;
import com.serasa.grain.repository.DockStockRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class CostAndMarginService {

    private final DockStockRepository dockStockRepository;
    private final MarginProperties marginProperties;

    public CostAndMarginService(DockStockRepository dockStockRepository,
                                MarginProperties marginProperties) {
        this.dockStockRepository = dockStockRepository;
        this.marginProperties = marginProperties;
    }

    public BigDecimal calculateLoadCost(BigDecimal netWeightKg, BigDecimal purchasePricePerTon) {
        BigDecimal tons = netWeightKg.divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
        return tons.multiply(purchasePricePerTon).setScale(4, RoundingMode.HALF_UP);
    }

    public BigDecimal calculateMargin(Long branchId, BigDecimal stockTons) {
        BigDecimal referenceMax = dockStockRepository.findMaxQuantityByBranchId(branchId);
        if (referenceMax.compareTo(BigDecimal.ZERO) <= 0) {
            return marginProperties.getMax();
        }
        BigDecimal ratio = stockTons.divide(referenceMax, 6, RoundingMode.HALF_UP);
        if (ratio.compareTo(BigDecimal.ONE) > 0) {
            ratio = BigDecimal.ONE;
        }
        BigDecimal range = marginProperties.getMax().subtract(marginProperties.getMin());
        return marginProperties.getMax().subtract(ratio.multiply(range)).setScale(4, RoundingMode.HALF_UP);
    }

    public BigDecimal calculateSalePricePerTon(BigDecimal purchasePricePerTon, BigDecimal margin) {
        return purchasePricePerTon.multiply(BigDecimal.ONE.add(margin)).setScale(4, RoundingMode.HALF_UP);
    }

    public BigDecimal calculateEstimatedRevenue(BigDecimal netWeightKg,
                                                BigDecimal purchasePricePerTon,
                                                BigDecimal margin) {
        BigDecimal tons = netWeightKg.divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
        BigDecimal salePrice = calculateSalePricePerTon(purchasePricePerTon, margin);
        return tons.multiply(salePrice).setScale(4, RoundingMode.HALF_UP);
    }
}
