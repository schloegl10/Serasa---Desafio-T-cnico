package com.serasa.grain.service;

import com.serasa.grain.domain.Branch;
import com.serasa.grain.domain.Scale;
import com.serasa.grain.dto.ScaleApiKeyResponse;
import com.serasa.grain.dto.ScaleRequest;
import com.serasa.grain.dto.ScaleResponse;
import com.serasa.grain.exception.BusinessException;
import com.serasa.grain.exception.ResourceNotFoundException;
import com.serasa.grain.repository.ScaleRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ScaleService {

    private final ScaleRepository scaleRepository;
    private final BranchService branchService;
    private final PasswordEncoder passwordEncoder;

    public ScaleService(ScaleRepository scaleRepository,
                        BranchService branchService,
                        PasswordEncoder passwordEncoder) {
        this.scaleRepository = scaleRepository;
        this.branchService = branchService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public ScaleApiKeyResponse create(ScaleRequest request) {
        scaleRepository.findByExternalId(request.externalId())
                .ifPresent(s -> {
                    throw new BusinessException("Balança já cadastrada: " + request.externalId());
                });
        Branch branch = branchService.getEntity(request.branchId());
        String apiKey = UUID.randomUUID().toString();
        Scale scale = new Scale();
        scale.setExternalId(request.externalId());
        scale.setBranch(branch);
        scale.setName(request.name());
        scale.setApiKeyHash(passwordEncoder.encode(apiKey));
        scale.setActive(true);
        Scale saved = scaleRepository.save(scale);
        return new ScaleApiKeyResponse(saved.getId(), saved.getExternalId(), apiKey);
    }

    @Transactional(readOnly = true)
    public ScaleResponse findById(Long id) {
        return toResponse(getEntity(id));
    }

    @Transactional(readOnly = true)
    public List<ScaleResponse> findAll() {
        return scaleRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public ScaleResponse update(Long id, ScaleRequest request) {
        Scale scale = getEntity(id);
        Branch branch = branchService.getEntity(request.branchId());
        scale.setExternalId(request.externalId());
        scale.setBranch(branch);
        scale.setName(request.name());
        return toResponse(scale);
    }

    @Transactional
    public void delete(Long id) {
        if (!scaleRepository.existsById(id)) {
            throw new ResourceNotFoundException("Balança não encontrada: " + id);
        }
        scaleRepository.deleteById(id);
    }

    @Transactional
    public ScaleApiKeyResponse rotateApiKey(Long id) {
        Scale scale = getEntity(id);
        String apiKey = UUID.randomUUID().toString();
        scale.setApiKeyHash(passwordEncoder.encode(apiKey));
        return new ScaleApiKeyResponse(scale.getId(), scale.getExternalId(), apiKey);
    }

    public Scale getEntity(Long id) {
        return scaleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Balança não encontrada: " + id));
    }

    public Scale getByExternalId(String externalId) {
        return scaleRepository.findByExternalId(externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Balança não encontrada: " + externalId));
    }

    public Scale authenticate(String apiKey) {
        return scaleRepository.findByActiveTrue().stream()
                .filter(scale -> passwordEncoder.matches(apiKey, scale.getApiKeyHash()))
                .findFirst()
                .orElseThrow(() -> new BusinessException("Balança não autorizada"));
    }

    private ScaleResponse toResponse(Scale scale) {
        return new ScaleResponse(
                scale.getId(),
                scale.getExternalId(),
                scale.getBranch().getId(),
                scale.getName(),
                scale.isActive(),
                scale.getCreatedAt()
        );
    }
}
