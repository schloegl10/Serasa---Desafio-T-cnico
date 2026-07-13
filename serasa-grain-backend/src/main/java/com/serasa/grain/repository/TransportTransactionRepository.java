package com.serasa.grain.repository;

import com.serasa.grain.domain.TransactionStatus;
import com.serasa.grain.domain.TransportTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TransportTransactionRepository extends JpaRepository<TransportTransaction, Long> {

    @Query("""
            SELECT t FROM TransportTransaction t
            JOIN FETCH t.truck
            JOIN FETCH t.grainType
            JOIN FETCH t.branch
            WHERE t.truck.plate = :plate AND t.status = :status
            """)
    Optional<TransportTransaction> findByTruckPlateAndStatus(
            @Param("plate") String plate,
            @Param("status") TransactionStatus status);

    boolean existsByTruckIdAndStatus(Long truckId, TransactionStatus status);

    List<TransportTransaction> findByBranchId(Long branchId);
}
