package com.serasa.grain.service.stabilization;

import com.serasa.grain.config.StabilizationProperties;
import com.serasa.grain.domain.Branch;
import com.serasa.grain.domain.GrainType;
import com.serasa.grain.domain.Scale;
import com.serasa.grain.domain.TransportTransaction;
import com.serasa.grain.domain.Truck;
import com.serasa.grain.domain.WeighingRecord;
import com.serasa.grain.repository.WeighingRecordRepository;
import com.serasa.grain.service.CostAndMarginService;
import com.serasa.grain.service.DockStockService;
import com.serasa.grain.service.ScaleService;
import com.serasa.grain.service.TransportTransactionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WeightStabilizationEngineTest {

    private static final String SCALE_ID = "scale-01";
    private static final String PLATE = "ABC1D23";

    @Mock
    private ScaleService scaleService;
    @Mock
    private TransportTransactionService transportTransactionService;
    @Mock
    private CostAndMarginService costAndMarginService;
    @Mock
    private DockStockService dockStockService;
    @Mock
    private WeighingRecordRepository weighingRecordRepository;

    @InjectMocks
    private WeightStabilizationEngine engine;

    private StabilizationProperties properties;

    @BeforeEach
    void setUp() {
        properties = new StabilizationProperties();
        properties.setWindowSize(5);
        properties.setMaxDeviationKg(new BigDecimal("5.0"));
        properties.setStableWindowsRequired(3);
        properties.setEmptyScaleThresholdKg(new BigDecimal("500.0"));

        engine = new WeightStabilizationEngine(
                properties, scaleService, transportTransactionService,
                costAndMarginService, dockStockService, weighingRecordRepository);
    }

    @Test
    void oscillatingReadingsDoNotPersist() {
        BigDecimal[] weights = {
                new BigDecimal("30000"), new BigDecimal("30020"), new BigDecimal("29980"),
                new BigDecimal("30025"), new BigDecimal("29975"), new BigDecimal("30030"),
                new BigDecimal("29970"), new BigDecimal("30035"), new BigDecimal("29965"),
                new BigDecimal("30040"), new BigDecimal("29960"), new BigDecimal("30045"),
                new BigDecimal("29955"), new BigDecimal("30050"), new BigDecimal("29950")
        };

        for (BigDecimal weight : weights) {
            engine.processReading(SCALE_ID, PLATE, weight, Instant.now());
        }

        verify(weighingRecordRepository, never()).save(any());
    }

    @Test
    void stableReadingsPersistSingleRecord() {
        stubSuccessfulPersistence();

        for (int i = 0; i < 20; i++) {
            engine.processReading(SCALE_ID, PLATE, new BigDecimal("30000.5"), Instant.now());
        }

        ArgumentCaptor<WeighingRecord> captor = ArgumentCaptor.forClass(WeighingRecord.class);
        verify(weighingRecordRepository).save(captor.capture());

        WeighingRecord record = captor.getValue();
        assertThat(record.getPlate()).isEqualTo(PLATE);
        assertThat(record.getGrossWeightKg()).isEqualByComparingTo("30000.5");
        assertThat(record.getTareKg()).isEqualByComparingTo("8000");
        assertThat(record.getNetWeightKg()).isEqualByComparingTo("22000.5");
        assertThat(record.getLoadCost()).isEqualByComparingTo("33000.7500");
        assertThat(record.getGrainType().getName()).isEqualTo("Soja");

        verify(transportTransactionService).complete(any());
        verify(dockStockService).addQuantity(eq(1L), eq(1L), any());
    }

    @Test
    void noOpenTransactionDoesNotPersist() {
        when(scaleService.getByExternalId(SCALE_ID)).thenReturn(buildScale(1L));
        when(transportTransactionService.findOpenByPlate(PLATE)).thenReturn(null);

        for (int i = 0; i < 20; i++) {
            engine.processReading(SCALE_ID, PLATE, new BigDecimal("30000"), Instant.now());
        }

        verify(weighingRecordRepository, never()).save(any());
    }

    @Test
    void branchMismatchDoesNotPersist() {
        Scale scale = buildScale(2L);
        TransportTransaction transaction = buildTransaction(1L);

        when(scaleService.getByExternalId(SCALE_ID)).thenReturn(scale);
        when(transportTransactionService.findOpenByPlate(PLATE)).thenReturn(transaction);

        for (int i = 0; i < 20; i++) {
            engine.processReading(SCALE_ID, PLATE, new BigDecimal("30000"), Instant.now());
        }

        verify(weighingRecordRepository, never()).save(any());
    }

    @Test
    void afterPersistedFlagNoDuplicateRecord() {
        stubSuccessfulPersistence();

        for (int i = 0; i < 25; i++) {
            engine.processReading(SCALE_ID, PLATE, new BigDecimal("30000"), Instant.now());
        }

        verify(weighingRecordRepository).save(any());
    }

    @Test
    void emptyScaleResetsStateForNewSession() {
        stubSuccessfulPersistence();

        for (int i = 0; i < 20; i++) {
            engine.processReading(SCALE_ID, PLATE, new BigDecimal("30000"), Instant.now());
        }
        verify(weighingRecordRepository).save(any());

        engine.processReading(SCALE_ID, PLATE, new BigDecimal("100"), Instant.now());

        ScaleStabilizationState state = engine.getStateForTest(SCALE_ID);
        assertThat(state).isNotNull();
        assertThat(state.isPersisted()).isFalse();
    }

    @Test
    void staleEmptyFromOtherPlateDoesNotResetCurrentSession() {
        stubSuccessfulPersistence();

        for (int i = 0; i < 8; i++) {
            engine.processReading(SCALE_ID, PLATE, new BigDecimal("30000"), Instant.now());
        }

        engine.processReading(SCALE_ID, "OTHER99", new BigDecimal("100"), Instant.now());

        ScaleStabilizationState state = engine.getStateForTest(SCALE_ID);
        assertThat(state.getCurrentPlate()).isEqualTo(PLATE);
        assertThat(state.isWindowFull(properties)).isTrue();
    }

    @Test
    void emptyAtExactThresholdDoesNotResetSession() {
        stubSuccessfulPersistence();

        for (int i = 0; i < 8; i++) {
            engine.processReading(SCALE_ID, PLATE, new BigDecimal("30000"), Instant.now());
        }

        engine.processReading(SCALE_ID, PLATE, new BigDecimal("500.0"), Instant.now());

        ScaleStabilizationState state = engine.getStateForTest(SCALE_ID);
        assertThat(state.getCurrentPlate()).isEqualTo(PLATE);
        assertThat(state.isWindowFull(properties)).isTrue();
    }

    @Test
    void grossBelowTareThrowsBusinessException() {
        Scale scale = buildScale(1L);
        TransportTransaction transaction = buildTransaction(1L, PLATE);
        transaction.getTruck().setTareWeightKg(new BigDecimal("8000"));

        when(scaleService.getByExternalId(SCALE_ID)).thenReturn(scale);
        when(transportTransactionService.findOpenByPlate(PLATE)).thenReturn(transaction);

        assertThatThrownBy(() -> {
            for (int i = 0; i < 20; i++) {
                engine.processReading(SCALE_ID, PLATE, new BigDecimal("7000"), Instant.now());
            }
        }).isInstanceOf(com.serasa.grain.exception.BusinessException.class)
                .hasMessageContaining("Peso líquido negativo");

        verify(weighingRecordRepository, never()).save(any());
        verify(transportTransactionService, never()).complete(any());
    }

    @Test
    void plateChangeIgnoredUntilEmptyThenAllowsNewSession() {
        Scale scale = buildScale(1L);
        TransportTransaction firstTx = buildTransaction(1L, PLATE);
        TransportTransaction secondTx = buildTransaction(1L, "XYZ9K88");

        when(scaleService.getByExternalId(SCALE_ID)).thenReturn(scale);
        when(transportTransactionService.findOpenByPlate(PLATE)).thenReturn(firstTx);
        when(transportTransactionService.findOpenByPlate("XYZ9K88")).thenReturn(secondTx);
        when(costAndMarginService.calculateLoadCost(any(), any())).thenReturn(new BigDecimal("33000.7500"));

        for (int i = 0; i < 20; i++) {
            engine.processReading(SCALE_ID, PLATE, new BigDecimal("30000"), Instant.now());
        }
        verify(weighingRecordRepository).save(any());

        // Outra placa com sessão ainda aberta é ignorada (sem empty).
        for (int i = 0; i < 20; i++) {
            engine.processReading(SCALE_ID, "XYZ9K88", new BigDecimal("31000"), Instant.now());
        }
        verify(weighingRecordRepository, org.mockito.Mockito.times(1)).save(any());

        engine.processReading(SCALE_ID, PLATE, new BigDecimal("100"), Instant.now());

        for (int i = 0; i < 20; i++) {
            engine.processReading(SCALE_ID, "XYZ9K88", new BigDecimal("31000"), Instant.now());
        }

        ArgumentCaptor<WeighingRecord> captor = ArgumentCaptor.forClass(WeighingRecord.class);
        verify(weighingRecordRepository, org.mockito.Mockito.times(2)).save(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(WeighingRecord::getPlate)
                .containsExactly(PLATE, "XYZ9K88");
    }

    private void stubSuccessfulPersistence() {
        Scale scale = buildScale(1L);
        TransportTransaction transaction = buildTransaction(1L, PLATE);

        when(scaleService.getByExternalId(SCALE_ID)).thenReturn(scale);
        when(transportTransactionService.findOpenByPlate(PLATE)).thenReturn(transaction);
        when(costAndMarginService.calculateLoadCost(any(), any())).thenReturn(new BigDecimal("33000.7500"));
    }

    private Scale buildScale(Long branchId) {
        Branch branch = new Branch();
        branch.setId(branchId);
        Scale scale = new Scale();
        scale.setId(1L);
        scale.setExternalId(SCALE_ID);
        scale.setBranch(branch);
        return scale;
    }

    private TransportTransaction buildTransaction(Long branchId) {
        return buildTransaction(branchId, PLATE);
    }

    private TransportTransaction buildTransaction(Long branchId, String plate) {
        Branch branch = new Branch();
        branch.setId(branchId);

        Truck truck = new Truck();
        truck.setId(1L);
        truck.setPlate(plate);
        truck.setTareWeightKg(new BigDecimal("8000"));

        GrainType grainType = new GrainType();
        grainType.setId(1L);
        grainType.setName("Soja");
        grainType.setPurchasePricePerTon(new BigDecimal("1500"));

        TransportTransaction transaction = new TransportTransaction();
        transaction.setId(1L);
        transaction.setTruck(truck);
        transaction.setGrainType(grainType);
        transaction.setBranch(branch);
        return transaction;
    }
}
