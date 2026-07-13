package com.serasa.grain.service;

import com.serasa.grain.domain.GrainType;
import com.serasa.grain.dto.GrainTypeRequest;
import com.serasa.grain.dto.GrainTypeResponse;
import com.serasa.grain.exception.BusinessException;
import com.serasa.grain.exception.ResourceNotFoundException;
import com.serasa.grain.repository.GrainTypeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class GrainTypeService {

    private final GrainTypeRepository grainTypeRepository;

    public GrainTypeService(GrainTypeRepository grainTypeRepository) {
        this.grainTypeRepository = grainTypeRepository;
    }

    @Transactional
    public GrainTypeResponse create(GrainTypeRequest request) {
        grainTypeRepository.findByName(request.name().trim())
                .ifPresent(g -> {
                    throw new BusinessException("Tipo de grão já cadastrado: " + request.name());
                });
        GrainType grainType = new GrainType();
        grainType.setName(request.name().trim());
        grainType.setPurchasePricePerTon(request.purchasePricePerTon());
        return toResponse(grainTypeRepository.save(grainType));
    }

    @Transactional(readOnly = true)
    public GrainTypeResponse findById(Long id) {
        return toResponse(getEntity(id));
    }

    @Transactional(readOnly = true)
    public List<GrainTypeResponse> findAll() {
        return grainTypeRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public GrainTypeResponse update(Long id, GrainTypeRequest request) {
        GrainType grainType = getEntity(id);
        grainType.setName(request.name().trim());
        grainType.setPurchasePricePerTon(request.purchasePricePerTon());
        return toResponse(grainType);
    }

    @Transactional
    public void delete(Long id) {
        if (!grainTypeRepository.existsById(id)) {
            throw new ResourceNotFoundException("Tipo de grão não encontrado: " + id);
        }
        grainTypeRepository.deleteById(id);
    }

    public GrainType getEntity(Long id) {
        return grainTypeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tipo de grão não encontrado: " + id));
    }

    private GrainTypeResponse toResponse(GrainType grainType) {
        return new GrainTypeResponse(
                grainType.getId(),
                grainType.getName(),
                grainType.getPurchasePricePerTon(),
                grainType.getCreatedAt()
        );
    }
}
