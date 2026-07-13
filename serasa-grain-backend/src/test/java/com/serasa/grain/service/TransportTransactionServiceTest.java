package com.serasa.grain.service;

import com.serasa.grain.domain.Branch;
import com.serasa.grain.domain.GrainType;
import com.serasa.grain.domain.TransactionStatus;
import com.serasa.grain.domain.TransportTransaction;
import com.serasa.grain.domain.Truck;
import com.serasa.grain.dto.TransportTransactionRequest;
import com.serasa.grain.exception.BusinessException;
import com.serasa.grain.repository.TransportTransactionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransportTransactionServiceTest {

    @Mock
    private TransportTransactionRepository transportTransactionRepository;
    @Mock
    private TruckService truckService;
    @Mock
    private GrainTypeService grainTypeService;
    @Mock
    private BranchService branchService;

    @InjectMocks
    private TransportTransactionService transportTransactionService;

    @Test
    void createOpenTransaction() {
        Truck truck = new Truck();
        truck.setId(1L);
        truck.setPlate("ABC1D23");

        GrainType grainType = new GrainType();
        grainType.setId(2L);
        grainType.setName("Soja");

        Branch branch = new Branch();
        branch.setId(3L);

        TransportTransaction saved = new TransportTransaction();
        saved.setId(10L);
        saved.setTruck(truck);
        saved.setGrainType(grainType);
        saved.setBranch(branch);
        saved.setStatus(TransactionStatus.OPEN);
        saved.setStartedAt(Instant.now());

        when(truckService.getEntity(1L)).thenReturn(truck);
        when(transportTransactionRepository.existsByTruckIdAndStatus(1L, TransactionStatus.OPEN)).thenReturn(false);
        when(grainTypeService.getEntity(2L)).thenReturn(grainType);
        when(branchService.getEntity(3L)).thenReturn(branch);
        when(transportTransactionRepository.save(any())).thenReturn(saved);

        var response = transportTransactionService.create(new TransportTransactionRequest(1L, 2L, 3L));

        assertThat(response.status()).isEqualTo(TransactionStatus.OPEN);
        assertThat(response.plate()).isEqualTo("ABC1D23");
        assertThat(response.grainTypeName()).isEqualTo("Soja");
    }

    @Test
    void rejectSecondOpenTransaction() {
        Truck truck = new Truck();
        truck.setId(1L);
        truck.setPlate("ABC1D23");
        when(truckService.getEntity(1L)).thenReturn(truck);
        when(transportTransactionRepository.existsByTruckIdAndStatus(1L, TransactionStatus.OPEN)).thenReturn(true);

        assertThatThrownBy(() -> transportTransactionService.create(
                new TransportTransactionRequest(1L, 1L, 1L)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void createAllowedWhenPreviousTransactionCompleted() {
        Truck truck = new Truck();
        truck.setId(1L);
        truck.setPlate("ABC1D23");

        GrainType grainType = new GrainType();
        grainType.setId(2L);
        grainType.setName("Milho");

        Branch branch = new Branch();
        branch.setId(3L);

        TransportTransaction saved = new TransportTransaction();
        saved.setId(11L);
        saved.setTruck(truck);
        saved.setGrainType(grainType);
        saved.setBranch(branch);
        saved.setStatus(TransactionStatus.OPEN);
        saved.setStartedAt(Instant.now());

        when(truckService.getEntity(1L)).thenReturn(truck);
        when(transportTransactionRepository.existsByTruckIdAndStatus(1L, TransactionStatus.OPEN)).thenReturn(false);
        when(grainTypeService.getEntity(2L)).thenReturn(grainType);
        when(branchService.getEntity(3L)).thenReturn(branch);
        when(transportTransactionRepository.save(any())).thenReturn(saved);

        var response = transportTransactionService.create(new TransportTransactionRequest(1L, 2L, 3L));

        assertThat(response.id()).isEqualTo(11L);
        assertThat(response.status()).isEqualTo(TransactionStatus.OPEN);
    }

    @Test
    void completeMarksTransactionCompleted() {
        TransportTransaction tx = new TransportTransaction();
        tx.setId(1L);
        tx.setStatus(TransactionStatus.OPEN);
        Truck truck = new Truck();
        truck.setId(1L);
        truck.setPlate("ABC1D23");
        tx.setTruck(truck);
        GrainType grain = new GrainType();
        grain.setId(1L);
        grain.setName("Soja");
        tx.setGrainType(grain);
        Branch branch = new Branch();
        branch.setId(1L);
        tx.setBranch(branch);

        when(transportTransactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        transportTransactionService.complete(tx);

        assertThat(tx.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(tx.getCompletedAt()).isNotNull();
    }
}
