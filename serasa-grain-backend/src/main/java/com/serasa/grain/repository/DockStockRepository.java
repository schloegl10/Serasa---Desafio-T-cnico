package com.serasa.grain.repository;

import com.serasa.grain.domain.DockStock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface DockStockRepository extends JpaRepository<DockStock, Long> {

    List<DockStock> findByBranchId(Long branchId);

    Optional<DockStock> findByBranchIdAndGrainTypeId(Long branchId, Long grainTypeId);

    @Query("SELECT COALESCE(MAX(d.quantityTons), 0) FROM DockStock d WHERE d.branch.id = :branchId")
    BigDecimal findMaxQuantityByBranchId(@Param("branchId") Long branchId);
}
