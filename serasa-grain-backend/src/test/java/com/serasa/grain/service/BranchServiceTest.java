package com.serasa.grain.service;

import com.serasa.grain.dto.BranchRequest;
import com.serasa.grain.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.serasa.grain.domain.Branch;
import com.serasa.grain.repository.BranchRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BranchServiceTest {

    @Mock
    private BranchRepository branchRepository;

    @InjectMocks
    private BranchService branchService;

    @Test
    void createValidBranch() {
        Branch saved = new Branch();
        saved.setId(1L);
        saved.setName("Filial SP");
        saved.setCity("São Paulo");
        saved.setState("SP");
        when(branchRepository.save(any())).thenReturn(saved);

        var response = branchService.create(new BranchRequest("Filial SP", "São Paulo", "SP"));

        assertThat(response.name()).isEqualTo("Filial SP");
        assertThat(response.state()).isEqualTo("SP");
    }

    @Test
    void rejectBlankName() {
        assertThatThrownBy(() -> branchService.create(new BranchRequest("  ", "São Paulo", "SP")))
                .isInstanceOf(BusinessException.class);
    }
}
