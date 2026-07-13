package com.serasa.grain.service.stabilization;

import com.serasa.grain.config.StabilizationProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class ScaleStabilizationStateTest {

    private StabilizationProperties properties;
    private ScaleStabilizationState state;

    @BeforeEach
    void setUp() {
        properties = new StabilizationProperties();
        properties.setWindowSize(5);
        properties.setMaxDeviationKg(new BigDecimal("5.0"));
        properties.setStableWindowsRequired(3);
        state = new ScaleStabilizationState();
    }

    @Test
    void unstableWindowWithHighDeviation() {
        for (int i = 0; i < 5; i++) {
            state.addReading(new BigDecimal(30000 + i * 20), properties);
        }
        assertThat(state.isWindowStable(properties)).isFalse();
    }

    @Test
    void stableWindowWithLowDeviation() {
        for (int i = 0; i < 5; i++) {
            state.addReading(new BigDecimal("30000.5"), properties);
        }
        assertThat(state.isWindowStable(properties)).isTrue();
    }

    @Test
    void resetClearsPersistedFlag() {
        state.setPersisted(true);
        state.reset();
        assertThat(state.isPersisted()).isFalse();
        assertThat(state.getStableWindowCount()).isZero();
    }

    @Test
    void unstableWindowResetsStableCount() {
        for (int i = 0; i < 5; i++) {
            state.addReading(new BigDecimal("30000"), properties);
        }
        state.incrementStableCount();
        assertThat(state.getStableWindowCount()).isEqualTo(1);

        state.addReading(new BigDecimal("31000"), properties);
        state.resetStableCount();
        assertThat(state.getStableWindowCount()).isZero();
    }

    @Test
    void medianUsesMiddleValuesForEvenWindowIgnoringOutlierMean() {
        // Janela par: 10, 20, 30, 1000 → mediana = (20+30)/2 = 25 (não a média ~265)
        state.addReading(new BigDecimal("10"), properties);
        state.addReading(new BigDecimal("20"), properties);
        state.addReading(new BigDecimal("30"), properties);
        state.addReading(new BigDecimal("1000"), properties);
        // windowSize=5; force overflow to keep last 5 is not needed; size=4 even
        assertThat(state.medianWeight()).isEqualByComparingTo("25.0000");
    }

    @Test
    void medianForOddWindowIsMiddleElement() {
        state.addReading(new BigDecimal("10"), properties);
        state.addReading(new BigDecimal("20"), properties);
        state.addReading(new BigDecimal("100"), properties);
        assertThat(state.medianWeight()).isEqualByComparingTo("20");
    }
}
