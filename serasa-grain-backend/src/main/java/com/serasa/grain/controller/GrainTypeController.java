package com.serasa.grain.controller;

import com.serasa.grain.dto.GrainTypeRequest;
import com.serasa.grain.dto.GrainTypeResponse;
import com.serasa.grain.service.GrainTypeService;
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
@RequestMapping("/api/v1/grain-types")
public class GrainTypeController {

    private final GrainTypeService grainTypeService;

    public GrainTypeController(GrainTypeService grainTypeService) {
        this.grainTypeService = grainTypeService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GrainTypeResponse create(@Valid @RequestBody GrainTypeRequest request) {
        return grainTypeService.create(request);
    }

    @GetMapping
    public List<GrainTypeResponse> findAll() {
        return grainTypeService.findAll();
    }

    @GetMapping("/{id}")
    public GrainTypeResponse findById(@PathVariable Long id) {
        return grainTypeService.findById(id);
    }

    @PutMapping("/{id}")
    public GrainTypeResponse update(@PathVariable Long id, @Valid @RequestBody GrainTypeRequest request) {
        return grainTypeService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        grainTypeService.delete(id);
    }
}
