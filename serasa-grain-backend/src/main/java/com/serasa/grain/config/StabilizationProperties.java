package com.serasa.grain.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@ConfigurationProperties(prefix = "stabilization")
public class StabilizationProperties {

    private int windowSize = 10;
    private BigDecimal maxDeviationKg = new BigDecimal("5.0");
    private int stableWindowsRequired = 3;
    private BigDecimal emptyScaleThresholdKg = new BigDecimal("500.0");

    public int getWindowSize() {
        return windowSize;
    }

    public void setWindowSize(int windowSize) {
        this.windowSize = windowSize;
    }

    public BigDecimal getMaxDeviationKg() {
        return maxDeviationKg;
    }

    public void setMaxDeviationKg(BigDecimal maxDeviationKg) {
        this.maxDeviationKg = maxDeviationKg;
    }

    public int getStableWindowsRequired() {
        return stableWindowsRequired;
    }

    public void setStableWindowsRequired(int stableWindowsRequired) {
        this.stableWindowsRequired = stableWindowsRequired;
    }

    public BigDecimal getEmptyScaleThresholdKg() {
        return emptyScaleThresholdKg;
    }

    public void setEmptyScaleThresholdKg(BigDecimal emptyScaleThresholdKg) {
        this.emptyScaleThresholdKg = emptyScaleThresholdKg;
    }
}
