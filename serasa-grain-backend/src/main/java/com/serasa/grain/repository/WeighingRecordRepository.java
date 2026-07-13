package com.serasa.grain.repository;

import com.serasa.grain.domain.WeighingRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface WeighingRecordRepository extends JpaRepository<WeighingRecord, Long> {

    @Query("""
            SELECT w FROM WeighingRecord w
            JOIN FETCH w.scale s
            JOIN FETCH w.grainType g
            WHERE s.branch.id = :branchId
              AND w.weighedAt >= :from
              AND w.weighedAt <= :to
            ORDER BY w.weighedAt DESC
            """)
    Page<WeighingRecord> findByBranchAndPeriod(
            @Param("branchId") Long branchId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);

    @Query("""
            SELECT COALESCE(SUM(w.netWeightKg), 0) FROM WeighingRecord w
            WHERE w.scale.branch.id = :branchId
              AND w.weighedAt >= :from AND w.weighedAt <= :to
            """)
    BigDecimal sumNetWeightByBranchAndPeriod(
            @Param("branchId") Long branchId,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("""
            SELECT COALESCE(SUM(w.loadCost), 0) FROM WeighingRecord w
            WHERE w.scale.branch.id = :branchId
              AND w.weighedAt >= :from AND w.weighedAt <= :to
            """)
    BigDecimal sumLoadCostByBranchAndPeriod(
            @Param("branchId") Long branchId,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("""
            SELECT w.grainType.id, w.grainType.name,
                   COALESCE(SUM(w.netWeightKg), 0),
                   COALESCE(SUM(w.loadCost), 0),
                   COUNT(w)
            FROM WeighingRecord w
            WHERE w.scale.branch.id = :branchId
              AND w.weighedAt >= :from AND w.weighedAt <= :to
            GROUP BY w.grainType.id, w.grainType.name
            """)
    List<Object[]> aggregateByGrainType(
            @Param("branchId") Long branchId,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("""
            SELECT COUNT(w) FROM WeighingRecord w
            WHERE w.scale.branch.id = :branchId
              AND w.weighedAt >= :from AND w.weighedAt <= :to
            """)
    long countByBranchAndPeriod(
            @Param("branchId") Long branchId,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("""
            SELECT w.plate,
                   MAX(w.transportTransaction.truck.id),
                   COALESCE(SUM(w.netWeightKg), 0),
                   COUNT(w),
                   COALESCE(SUM(w.loadCost), 0)
            FROM WeighingRecord w
            WHERE w.scale.branch.id = :branchId
              AND w.weighedAt >= :from AND w.weighedAt <= :to
            GROUP BY w.plate
            ORDER BY SUM(w.netWeightKg) DESC
            """)
    List<Object[]> aggregateByTruck(
            @Param("branchId") Long branchId,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("""
            SELECT w.scale.id, w.scale.externalId,
                   COUNT(w),
                   COALESCE(SUM(w.netWeightKg), 0)
            FROM WeighingRecord w
            WHERE w.scale.branch.id = :branchId
              AND w.weighedAt >= :from AND w.weighedAt <= :to
            GROUP BY w.scale.id, w.scale.externalId
            ORDER BY COUNT(w) DESC
            """)
    List<Object[]> aggregateByScale(
            @Param("branchId") Long branchId,
            @Param("from") Instant from,
            @Param("to") Instant to);
}
