package com.serasa.grain.controller;

import com.serasa.grain.dto.DockStockRequest;
import com.serasa.grain.dto.DockStockResponse;
import com.serasa.grain.service.DockStockService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/branches/{branchId}/dock-stock")
public class DockStockController {

    private final DockStockService dockStockService;

    public DockStockController(DockStockService dockStockService) {
        this.dockStockService = dockStockService;
    }

    @GetMapping
    public List<DockStockResponse> findByBranch(@PathVariable Long branchId) {
        return dockStockService.findByBranch(branchId);
    }

    @PutMapping
    public DockStockResponse upsert(@PathVariable Long branchId,
                                    @Valid @RequestBody DockStockRequest request) {
        return dockStockService.upsert(branchId, request);
    }
}
