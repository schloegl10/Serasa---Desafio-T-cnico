package com.serasa.grain.service;

import com.serasa.grain.domain.Branch;
import com.serasa.grain.domain.GrainType;
import com.serasa.grain.domain.TransactionStatus;
import com.serasa.grain.domain.TransportTransaction;
import com.serasa.grain.domain.Truck;
import com.serasa.grain.dto.TransportTransactionRequest;
import com.serasa.grain.dto.TransportTransactionResponse;
import com.serasa.grain.exception.BusinessException;
import com.serasa.grain.exception.ResourceNotFoundException;
import com.serasa.grain.repository.TransportTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class TransportTransactionService {

    private final TransportTransactionRepository transportTransactionRepository;
    private final TruckService truckService;
    private final GrainTypeService grainTypeService;
    private final BranchService branchService;

    public TransportTransactionService(TransportTransactionRepository transportTransactionRepository,
                                       TruckService truckService,
                                       GrainTypeService grainTypeService,
                                       BranchService branchService) {
        this.transportTransactionRepository = transportTransactionRepository;
        this.truckService = truckService;
        this.grainTypeService = grainTypeService;
        this.branchService = branchService;
    }

    @Transactional
    public TransportTransactionResponse create(TransportTransactionRequest request) {
        Truck truck = truckService.getEntity(request.truckId());
        if (transportTransactionRepository.existsByTruckIdAndStatus(truck.getId(), TransactionStatus.OPEN)) {
            throw new BusinessException("Caminhão já possui transação aberta: " + truck.getPlate());
        }
        GrainType grainType = grainTypeService.getEntity(request.grainTypeId());
        Branch branch = branchService.getEntity(request.branchId());

        TransportTransaction transaction = new TransportTransaction();
        transaction.setTruck(truck);
        transaction.setGrainType(grainType);
        transaction.setBranch(branch);
        transaction.setStatus(TransactionStatus.OPEN);
        transaction.setStartedAt(Instant.now());
        return toResponse(transportTransactionRepository.save(transaction));
    }

    @Transactional(readOnly = true)
    public TransportTransactionResponse findById(Long id) {
        return toResponse(getEntity(id));
    }

    @Transactional(readOnly = true)
    public List<TransportTransactionResponse> findAll() {
        return transportTransactionRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public TransportTransaction findOpenByPlate(String plate) {
        return transportTransactionRepository
                .findByTruckPlateAndStatus(plate, TransactionStatus.OPEN)
                .orElse(null);
    }

    @Transactional
    public void complete(TransportTransaction transaction) {
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(Instant.now());
        transportTransactionRepository.save(transaction);
    }

    public TransportTransaction getEntity(Long id) {
        return transportTransactionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Transação não encontrada: " + id));
    }

    private TransportTransactionResponse toResponse(TransportTransaction transaction) {
        return new TransportTransactionResponse(
                transaction.getId(),
                transaction.getTruck().getId(),
                transaction.getTruck().getPlate(),
                transaction.getGrainType().getId(),
                transaction.getGrainType().getName(),
                transaction.getBranch().getId(),
                transaction.getStatus(),
                transaction.getStartedAt(),
                transaction.getCompletedAt()
        );
    }
}
