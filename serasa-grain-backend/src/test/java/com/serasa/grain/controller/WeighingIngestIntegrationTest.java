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
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class WeighingIngestIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private WeighingRecordRepository weighingRecordRepository;

    @Autowired
    private IdempotencyKeyRepository idempotencyKeyRepository;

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

    private String apiKey;
    private String scaleExternalId;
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

        plate = "AB" + UUID.randomUUID().toString().substring(0, 4).toUpperCase() + "23";
        scaleExternalId = "scale-" + UUID.randomUUID().toString().substring(0, 8);

        var branchResponse = mockMvc.perform(post("/api/v1/branches")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BranchRequest("Filial", "Cidade", "SP"))))
                .andExpect(status().isCreated())
                .andReturn();

        Long branchId = objectMapper.readTree(branchResponse.getResponse().getContentAsString()).get("id").asLong();

        var grainResponse = mockMvc.perform(post("/api/v1/grain-types")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new GrainTypeRequest("Soja", new BigDecimal("1500")))))
                .andExpect(status().isCreated())
                .andReturn();
        Long grainTypeId = objectMapper.readTree(grainResponse.getResponse().getContentAsString()).get("id").asLong();

        var truckResponse = mockMvc.perform(post("/api/v1/trucks")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TruckRequest(plate, new BigDecimal("8000")))))
                .andExpect(status().isCreated())
                .andReturn();
        Long truckId = objectMapper.readTree(truckResponse.getResponse().getContentAsString()).get("id").asLong();

        var scaleResponse = mockMvc.perform(post("/api/v1/scales")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ScaleRequest(scaleExternalId, branchId, "Balança 1"))))
                .andExpect(status().isCreated())
                .andReturn();
        apiKey = objectMapper.readTree(scaleResponse.getResponse().getContentAsString()).get("apiKey").asText();

        mockMvc.perform(post("/api/v1/transport-transactions")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TransportTransactionRequest(truckId, grainTypeId, branchId))))
                .andExpect(status().isCreated());
    }

    @Test
    void ingestReturnsAccepted() throws Exception {
        String body = String.format("{\"id\":\"%s\",\"plate\":\"%s\",\"weight\":\"30000\"}", scaleExternalId, plate);
        mockMvc.perform(post("/api/v1/weighings/ingest")
                        .header("X-Scale-Api-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isAccepted());
    }

    @Test
    void rejectWithoutApiKey() throws Exception {
        String body = String.format("{\"id\":\"%s\",\"plate\":\"%s\",\"weight\":\"30000\"}", scaleExternalId, plate);
        mockMvc.perform(post("/api/v1/weighings/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void stabilizedWeightCreatesSingleRecord() throws Exception {
        for (int i = 0; i < 40; i++) {
            String body = String.format("{\"id\":\"%s\",\"plate\":\"%s\",\"weight\":\"%.2f\"}",
                    scaleExternalId, plate, 30000.0 + (i % 3) * 0.5);
            mockMvc.perform(post("/api/v1/weighings/ingest")
                            .header("X-Scale-Api-Key", apiKey)
                            .header("X-Idempotency-Key", UUID.randomUUID().toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isAccepted());
        }

        TimeUnit.SECONDS.sleep(5);
        assertThat(weighingRecordRepository.count()).isEqualTo(1);
    }

    @Test
    void rejectMismatchedScaleIdInBody() throws Exception {
        String body = String.format("{\"id\":\"outra-balanca\",\"plate\":\"%s\",\"weight\":\"30000\"}", plate);
        mockMvc.perform(post("/api/v1/weighings/ingest")
                        .header("X-Scale-Api-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void idempotencyKeyPreventsDuplicateProcessing() throws Exception {
        String body = String.format("{\"id\":\"%s\",\"plate\":\"%s\",\"weight\":\"30000\"}", scaleExternalId, plate);
        String key = UUID.randomUUID().toString();
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/weighings/ingest")
                            .header("X-Scale-Api-Key", apiKey)
                            .header("X-Idempotency-Key", key)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isAccepted());
        }
    }

    @Test
    void rejectInvalidApiKey() throws Exception {
        String body = String.format("{\"id\":\"%s\",\"plate\":\"%s\",\"weight\":\"30000\"}", scaleExternalId, plate);
        mockMvc.perform(post("/api/v1/weighings/ingest")
                        .header("X-Scale-Api-Key", "not-a-valid-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectNegativeWeight() throws Exception {
        String body = String.format("{\"id\":\"%s\",\"plate\":\"%s\",\"weight\":\"-10\"}", scaleExternalId, plate);
        mockMvc.perform(post("/api/v1/weighings/ingest")
                        .header("X-Scale-Api-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectNonNumericWeight() throws Exception {
        String body = String.format("{\"id\":\"%s\",\"plate\":\"%s\",\"weight\":\"abc\"}", scaleExternalId, plate);
        mockMvc.perform(post("/api/v1/weighings/ingest")
                        .header("X-Scale-Api-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectBlankPlate() throws Exception {
        String body = String.format("{\"id\":\"%s\",\"plate\":\"\",\"weight\":\"30000\"}", scaleExternalId);
        mockMvc.perform(post("/api/v1/weighings/ingest")
                        .header("X-Scale-Api-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void acceptCommaDecimalWeight() throws Exception {
        String body = String.format("{\"id\":\"%s\",\"plate\":\"%s\",\"weight\":\"30000,50\"}", scaleExternalId, plate);
        mockMvc.perform(post("/api/v1/weighings/ingest")
                        .header("X-Scale-Api-Key", apiKey)
                        .header("X-Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isAccepted());
    }

    @Test
    void rejectInactiveScale() throws Exception {
        var scale = scaleRepository.findByExternalId(scaleExternalId).orElseThrow();
        scale.setActive(false);
        scaleRepository.save(scale);

        String body = String.format("{\"id\":\"%s\",\"plate\":\"%s\",\"weight\":\"30000\"}", scaleExternalId, plate);
        mockMvc.perform(post("/api/v1/weighings/ingest")
                        .header("X-Scale-Api-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rotatedApiKeyInvalidatesOldKey() throws Exception {
        var scale = scaleRepository.findByExternalId(scaleExternalId).orElseThrow();
        var rotateResponse = mockMvc.perform(post("/api/v1/scales/" + scale.getId() + "/rotate-api-key")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andReturn();
        String newKey = objectMapper.readTree(rotateResponse.getResponse().getContentAsString())
                .get("apiKey").asText();

        String body = String.format("{\"id\":\"%s\",\"plate\":\"%s\",\"weight\":\"30000\"}", scaleExternalId, plate);
        mockMvc.perform(post("/api/v1/weighings/ingest")
                        .header("X-Scale-Api-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/weighings/ingest")
                        .header("X-Scale-Api-Key", newKey)
                        .header("X-Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isAccepted());
    }
}
