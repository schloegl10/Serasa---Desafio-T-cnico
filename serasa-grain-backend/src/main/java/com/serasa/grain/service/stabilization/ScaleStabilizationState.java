package com.serasa.grain.service.stabilization;

import com.serasa.grain.config.StabilizationProperties;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

public class ScaleStabilizationState {

    private final Deque<BigDecimal> window = new ArrayDeque<>();
    private int stableWindowCount;
    private boolean persisted;
    private String currentPlate;

    public void addReading(BigDecimal weight, StabilizationProperties properties) {
        if (window.size() >= properties.getWindowSize()) {
            window.removeFirst();
        }
        window.addLast(weight);
    }

    public boolean isWindowFull(StabilizationProperties properties) {
        return window.size() >= properties.getWindowSize();
    }

    public boolean isWindowStable(StabilizationProperties properties) {
        if (!isWindowFull(properties)) {
            return false;
        }
        BigDecimal min = Collections.min(window);
        BigDecimal max = Collections.max(window);
        return max.subtract(min).compareTo(properties.getMaxDeviationKg()) <= 0;
    }

    public void incrementStableCount() {
        stableWindowCount++;
    }

    public void resetStableCount() {
        stableWindowCount = 0;
    }

    public int getStableWindowCount() {
        return stableWindowCount;
    }

    public boolean isPersisted() {
        return persisted;
    }

    public void setPersisted(boolean persisted) {
        this.persisted = persisted;
    }

    public String getCurrentPlate() {
        return currentPlate;
    }

    public void setCurrentPlate(String currentPlate) {
        this.currentPlate = currentPlate;
    }

    public BigDecimal medianWeight() {
        List<BigDecimal> sorted = new ArrayList<>(window);
        Collections.sort(sorted);
        int mid = sorted.size() / 2;
        if (sorted.size() % 2 == 0) {
            return sorted.get(mid - 1).add(sorted.get(mid))
                    .divide(BigDecimal.valueOf(2), 4, java.math.RoundingMode.HALF_UP);
        }
        return sorted.get(mid);
    }

    public void reset() {
        window.clear();
        stableWindowCount = 0;
        persisted = false;
        currentPlate = null;
    }
}
