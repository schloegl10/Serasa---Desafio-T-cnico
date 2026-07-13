package com.serasa.grain.service;

import com.serasa.grain.domain.Branch;
import com.serasa.grain.dto.BranchRequest;
import com.serasa.grain.dto.BranchResponse;
import com.serasa.grain.exception.BusinessException;
import com.serasa.grain.exception.ResourceNotFoundException;
import com.serasa.grain.repository.BranchRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class BranchService {

    private final BranchRepository branchRepository;

    public BranchService(BranchRepository branchRepository) {
        this.branchRepository = branchRepository;
    }

    @Transactional
    public BranchResponse create(BranchRequest request) {
        if (request.name().isBlank()) {
            throw new BusinessException("Nome da filial é obrigatório");
        }
        Branch branch = new Branch();
        branch.setName(request.name().trim());
        branch.setCity(request.city().trim());
        branch.setState(request.state().trim().toUpperCase());
        return toResponse(branchRepository.save(branch));
    }

    @Transactional(readOnly = true)
    public BranchResponse findById(Long id) {
        return toResponse(getEntity(id));
    }

    @Transactional(readOnly = true)
    public List<BranchResponse> findAll() {
        return branchRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public BranchResponse update(Long id, BranchRequest request) {
        Branch branch = getEntity(id);
        branch.setName(request.name().trim());
        branch.setCity(request.city().trim());
        branch.setState(request.state().trim().toUpperCase());
        return toResponse(branch);
    }

    @Transactional
    public void delete(Long id) {
        if (!branchRepository.existsById(id)) {
            throw new ResourceNotFoundException("Filial não encontrada: " + id);
        }
        branchRepository.deleteById(id);
    }

    public Branch getEntity(Long id) {
        return branchRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Filial não encontrada: " + id));
    }

    private BranchResponse toResponse(Branch branch) {
        return new BranchResponse(
                branch.getId(),
                branch.getName(),
                branch.getCity(),
                branch.getState(),
                branch.getCreatedAt()
        );
    }
}
