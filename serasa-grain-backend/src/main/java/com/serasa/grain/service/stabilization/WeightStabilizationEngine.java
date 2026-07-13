package com.serasa.grain.service.stabilization;

import com.serasa.grain.config.StabilizationProperties;
import com.serasa.grain.domain.GrainType;
import com.serasa.grain.domain.Scale;
import com.serasa.grain.domain.TransportTransaction;
import com.serasa.grain.domain.WeighingRecord;
import com.serasa.grain.exception.BusinessException;
import com.serasa.grain.repository.WeighingRecordRepository;
import com.serasa.grain.service.CostAndMarginService;
import com.serasa.grain.service.DockStockService;
import com.serasa.grain.service.ScaleService;
import com.serasa.grain.service.TransportTransactionService;
import com.serasa.grain.util.PlateUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class WeightStabilizationEngine {

    private static final Logger log = LoggerFactory.getLogger(WeightStabilizationEngine.class);

    private final Map<String, ScaleStabilizationState> states = new ConcurrentHashMap<>();
    private final StabilizationProperties properties;
    private final ScaleService scaleService;
    private final TransportTransactionService transportTransactionService;
    private final CostAndMarginService costAndMarginService;
    private final DockStockService dockStockService;
    private final WeighingRecordRepository weighingRecordRepository;

    public WeightStabilizationEngine(StabilizationProperties properties,
                                     ScaleService scaleService,
                                     TransportTransactionService transportTransactionService,
                                     CostAndMarginService costAndMarginService,
                                     DockStockService dockStockService,
                                     WeighingRecordRepository weighingRecordRepository) {
        this.properties = properties;
        this.scaleService = scaleService;
        this.transportTransactionService = transportTransactionService;
        this.costAndMarginService = costAndMarginService;
        this.dockStockService = dockStockService;
        this.weighingRecordRepository = weighingRecordRepository;
    }

    @Transactional
    public void processReading(String scaleExternalId, String plate, BigDecimal weight, Instant receivedAt) {
        String normalizedPlate = PlateUtils.normalize(plate);
        ScaleStabilizationState state = states.computeIfAbsent(scaleExternalId, key -> new ScaleStabilizationState());

        // Um lock por balança evita double-persist e estado inconsistente sob leituras concorrentes.
        synchronized (state) {
            if (weight.compareTo(properties.getEmptyScaleThresholdKg()) < 0) {
                // Empty só encerra a sessão da placa atual (evita backlog async de outra sessão).
                if (state.getCurrentPlate() == null || state.getCurrentPlate().equals(normalizedPlate)) {
                    state.reset();
                }
                return;
            }

            if (state.isPersisted()) {
                return;
            }

            // Sessão em andamento: ignora leituras de outra placa (backlog async).
            // Nova sessão só começa após empty da placa atual (reset).
            if (state.getCurrentPlate() != null && !state.getCurrentPlate().equals(normalizedPlate)) {
                return;
            }

            state.setCurrentPlate(normalizedPlate);
            state.addReading(weight, properties);

            if (!state.isWindowFull(properties)) {
                return;
            }

            if (state.isWindowStable(properties)) {
                state.incrementStableCount();
            } else {
                state.resetStableCount();
            }

            if (state.getStableWindowCount() >= properties.getStableWindowsRequired()) {
                persistStabilizedWeight(scaleExternalId, normalizedPlate, state.medianWeight(), receivedAt);
                state.setPersisted(true);
            }
        }
    }

    private void persistStabilizedWeight(String scaleExternalId,
                                         String plate,
                                         BigDecimal grossWeight,
                                         Instant weighedAt) {
        Scale scale = scaleService.getByExternalId(scaleExternalId);
        TransportTransaction transaction = transportTransactionService.findOpenByPlate(plate);

        if (transaction == null) {
            log.warn("Nenhuma transação aberta para placa {} na balança {}", plate, scaleExternalId);
            return;
        }

        if (!transaction.getBranch().getId().equals(scale.getBranch().getId())) {
            log.warn("Filial da balança {} difere da transação da placa {}", scaleExternalId, plate);
            return;
        }

        BigDecimal tare = transaction.getTruck().getTareWeightKg();
        BigDecimal netWeight = grossWeight.subtract(tare);
        if (netWeight.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("Peso líquido negativo para placa " + plate);
        }

        GrainType grainType = transaction.getGrainType();
        BigDecimal loadCost = costAndMarginService.calculateLoadCost(netWeight, grainType.getPurchasePricePerTon());

        WeighingRecord record = new WeighingRecord();
        record.setPlate(plate);
        record.setGrossWeightKg(grossWeight);
        record.setTareKg(tare);
        record.setNetWeightKg(netWeight);
        record.setWeighedAt(weighedAt);
        record.setScale(scale);
        record.setGrainType(grainType);
        record.setLoadCost(loadCost);
        record.setTransportTransaction(transaction);
        weighingRecordRepository.save(record);

        transportTransactionService.complete(transaction);

        BigDecimal tons = netWeight.divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
        dockStockService.addQuantity(transaction.getBranch().getId(), grainType.getId(), tons);

        log.info("Pesagem estabilizada persistida: placa={}, peso={}, balança={}", plate, grossWeight, scaleExternalId);
    }

    ScaleStabilizationState getStateForTest(String scaleExternalId) {
        return states.get(scaleExternalId);
    }
}
