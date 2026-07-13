package com.serasa.grain.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.serasa.grain.AbstractIntegrationTest;
import com.serasa.grain.dto.BranchRequest;
import com.serasa.grain.dto.GrainTypeRequest;
import com.serasa.grain.dto.ScaleRequest;
import com.serasa.grain.dto.TransportTransactionRequest;
import com.serasa.grain.dto.TruckRequest;
import com.serasa.grain.repository.BranchRepository;
import com.serasa.grain.repository.DockStockRepository;
import com.serasa.grain.repository.GrainTypeRepository;
import com.serasa.grain.repository.IdempotencyKeyRepository;
import com.serasa.grain.repository.ScaleRepository;
import com.serasa.grain.repository.TransportTransactionRepository;
import com.serasa.grain.repository.TruckRepository;
import com.serasa.grain.repository.WeighingRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class SecurityAndDomainLimitsIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private IdempotencyKeyRepository idempotencyKeyRepository;
    @Autowired
    private WeighingRecordRepository weighingRecordRepository;
    @Autowired
    private TransportTransactionRepository transportTransactionRepository;
    @Autowired
    private ScaleRepository scaleRepository;
    @Autowired
    private TruckRepository truckRepository;
    @Autowired
    private DockStockRepository dockStockRepository;
    @Autowired
    private GrainTypeRepository grainTypeRepository;
    @Autowired
    private BranchRepository branchRepository;

    private Long branchId;
    private Long grainTypeId;
    private Long truckId;
    private String plate;

    @BeforeEach
    void setUp() throws Exception {
        idempotencyKeyRepository.deleteAll();
        weighingRecordRepository.deleteAll();
        transportTransactionRepository.deleteAll();
        scaleRepository.deleteAll();
        truckRepository.deleteAll();
        dockStockRepository.deleteAll();
        grainTypeRepository.deleteAll();
        branchRepository.deleteAll();

        plate = "LM" + UUID.randomUUID().toString().substring(0, 4).toUpperCase() + "99";

        var branchResponse = mockMvc.perform(post("/api/v1/branches")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BranchRequest("Filial Limite", "SP", "SP"))))
                .andExpect(status().isCreated())
                .andReturn();
        branchId = objectMapper.readTree(branchResponse.getResponse().getContentAsString()).get("id").asLong();

        String grainName = "Grao-" + UUID.randomUUID().toString().substring(0, 6);
        var grainResponse = mockMvc.perform(post("/api/v1/grain-types")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new GrainTypeRequest(grainName, new BigDecimal("1500")))))
                .andExpect(status().isCreated())
                .andReturn();
        grainTypeId = objectMapper.readTree(grainResponse.getResponse().getContentAsString()).get("id").asLong();

        var truckResponse = mockMvc.perform(post("/api/v1/trucks")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TruckRequest(plate, new BigDecimal("8000")))))
                .andExpect(status().isCreated())
                .andReturn();
        truckId = objectMapper.readTree(truckResponse.getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void adminEndpointWithoutAuthReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/branches"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminEndpointWithBadPasswordReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/branches").with(httpBasic("admin", "wrong")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void reportsWithoutAuthReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/reports/summary")
                        .param("branchId", branchId.toString())
                        .param("from", "2026-01-01T00:00:00Z")
                        .param("to", "2026-12-31T23:59:59Z"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateTruckPlateReturns422() throws Exception {
        mockMvc.perform(post("/api/v1/trucks")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TruckRequest(plate, new BigDecimal("8000")))))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void secondOpenTransactionReturns422() throws Exception {
        var body = objectMapper.writeValueAsString(
                new TransportTransactionRequest(truckId, grainTypeId, branchId));
        mockMvc.perform(post("/api/v1/transport-transactions")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/transport-transactions")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void duplicateScaleExternalIdReturns422() throws Exception {
        String externalId = "scale-dup-" + UUID.randomUUID().toString().substring(0, 8);
        var body = objectMapper.writeValueAsString(new ScaleRequest(externalId, branchId, "B1"));

        mockMvc.perform(post("/api/v1/scales")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/scales")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void blankBranchNameReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/branches")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BranchRequest("  ", "City", "SP"))))
                .andExpect(status().isBadRequest());
    }
}
