package com.serasa.grain.service;

import com.serasa.grain.domain.Truck;
import com.serasa.grain.dto.TruckRequest;
import com.serasa.grain.dto.TruckResponse;
import com.serasa.grain.exception.BusinessException;
import com.serasa.grain.exception.ResourceNotFoundException;
import com.serasa.grain.repository.TruckRepository;
import com.serasa.grain.util.PlateUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class TruckService {

    private final TruckRepository truckRepository;

    public TruckService(TruckRepository truckRepository) {
        this.truckRepository = truckRepository;
    }

    @Transactional
    public TruckResponse create(TruckRequest request) {
        String plate = PlateUtils.normalize(request.plate());
        if (request.tareWeightKg() == null || request.tareWeightKg().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("Tara deve ser zero ou positiva");
        }
        if (truckRepository.existsByPlate(plate)) {
            throw new BusinessException("Caminhão já cadastrado com placa: " + plate);
        }
        Truck truck = new Truck();
        truck.setPlate(plate);
        truck.setTareWeightKg(request.tareWeightKg());
        return toResponse(truckRepository.save(truck));
    }

    @Transactional(readOnly = true)
    public TruckResponse findById(Long id) {
        return toResponse(getEntity(id));
    }

    @Transactional(readOnly = true)
    public List<TruckResponse> findAll() {
        return truckRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public TruckResponse update(Long id, TruckRequest request) {
        Truck truck = getEntity(id);
        truck.setTareWeightKg(request.tareWeightKg());
        return toResponse(truck);
    }

    @Transactional
    public void delete(Long id) {
        if (!truckRepository.existsById(id)) {
            throw new ResourceNotFoundException("Caminhão não encontrado: " + id);
        }
        truckRepository.deleteById(id);
    }

    public Truck getEntity(Long id) {
        return truckRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Caminhão não encontrado: " + id));
    }

    public Truck getByPlate(String plate) {
        return truckRepository.findByPlate(PlateUtils.normalize(plate))
                .orElseThrow(() -> new ResourceNotFoundException("Caminhão não encontrado: " + plate));
    }

    private TruckResponse toResponse(Truck truck) {
        return new TruckResponse(
                truck.getId(),
                truck.getPlate(),
                truck.getTareWeightKg(),
                truck.getCreatedAt()
        );
    }
}
