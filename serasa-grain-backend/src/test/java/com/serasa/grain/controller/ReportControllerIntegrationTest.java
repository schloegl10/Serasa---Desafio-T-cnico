package com.serasa.grain.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.serasa.grain.AbstractIntegrationTest;
import com.serasa.grain.dto.BranchRequest;
import com.serasa.grain.dto.GrainTypeRequest;
import com.serasa.grain.dto.TruckRequest;
import com.serasa.grain.repository.BranchRepository;
import com.serasa.grain.repository.GrainTypeRepository;
import com.serasa.grain.repository.TruckRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class ReportControllerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private BranchRepository branchRepository;

    @Autowired
    private GrainTypeRepository grainTypeRepository;

    @Autowired
    private TruckRepository truckRepository;

    private Long branchId;

    @BeforeEach
    void setUp() throws Exception {
        truckRepository.deleteAll();
        grainTypeRepository.deleteAll();
        branchRepository.deleteAll();

        var branchResponse = mockMvc.perform(post("/api/v1/branches")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BranchRequest("Filial", "Cidade", "SP"))))
                .andExpect(status().isCreated())
                .andReturn();
        branchId = objectMapper.readTree(branchResponse.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/v1/grain-types")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new GrainTypeRequest("Soja", new BigDecimal("1500")))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/trucks")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TruckRequest("ABC1D23", new BigDecimal("8000")))))
                .andExpect(status().isCreated());
    }

    @Test
    void byGrainTypeCsvExport() throws Exception {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-31T23:59:59Z");

        mockMvc.perform(get("/api/v1/reports/by-grain-type")
                        .with(httpBasic("admin", "admin123"))
                        .param("branchId", branchId.toString())
                        .param("from", from.toString())
                        .param("to", to.toString())
                        .param("format", "csv"))
                .andExpect(status().isOk())
                .andExpect(header().exists("Content-Disposition"));
    }

    @Test
    void byTruckCsvExport() throws Exception {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-31T23:59:59Z");

        mockMvc.perform(get("/api/v1/reports/by-truck")
                        .with(httpBasic("admin", "admin123"))
                        .param("branchId", branchId.toString())
                        .param("from", from.toString())
                        .param("to", to.toString())
                        .param("format", "csv"))
                .andExpect(status().isOk())
                .andExpect(header().exists("Content-Disposition"));
    }

    @Test
    void byTruckReturnsOk() throws Exception {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-31T23:59:59Z");

        mockMvc.perform(get("/api/v1/reports/by-truck")
                        .with(httpBasic("admin", "admin123"))
                        .param("branchId", branchId.toString())
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isOk());
    }

    @Test
    void scaleUtilizationReturnsOk() throws Exception {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-31T23:59:59Z");

        mockMvc.perform(get("/api/v1/reports/scale-utilization")
                        .with(httpBasic("admin", "admin123"))
                        .param("branchId", branchId.toString())
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isOk());
    }
}
