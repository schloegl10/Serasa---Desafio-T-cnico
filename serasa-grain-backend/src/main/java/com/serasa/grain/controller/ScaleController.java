package com.serasa.grain.controller;

import com.serasa.grain.dto.ScaleApiKeyResponse;
import com.serasa.grain.dto.ScaleRequest;
import com.serasa.grain.dto.ScaleResponse;
import com.serasa.grain.service.ScaleService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/scales")
public class ScaleController {

    private final ScaleService scaleService;

    public ScaleController(ScaleService scaleService) {
        this.scaleService = scaleService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ScaleApiKeyResponse create(@Valid @RequestBody ScaleRequest request) {
        return scaleService.create(request);
    }

    @GetMapping
    public List<ScaleResponse> findAll() {
        return scaleService.findAll();
    }

    @GetMapping("/{id}")
    public ScaleResponse findById(@PathVariable Long id) {
        return scaleService.findById(id);
    }

    @PutMapping("/{id}")
    public ScaleResponse update(@PathVariable Long id, @Valid @RequestBody ScaleRequest request) {
        return scaleService.update(id, request);
    }

    @PostMapping("/{id}/rotate-api-key")
    public ScaleApiKeyResponse rotateApiKey(@PathVariable Long id) {
        return scaleService.rotateApiKey(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        scaleService.delete(id);
    }
}
