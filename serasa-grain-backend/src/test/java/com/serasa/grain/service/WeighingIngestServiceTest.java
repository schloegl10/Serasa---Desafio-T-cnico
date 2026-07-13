package com.serasa.grain.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WeighingIngestServiceTest {

    private final WeighingIngestService service = new WeighingIngestService(null, null, null);

    @Test
    void parseValidWeight() {
        assertThat(service.parseWeight("32500.5")).isEqualByComparingTo("32500.5");
        assertThat(service.parseWeight("32500")).isEqualByComparingTo("32500");
    }

    @Test
    void parseCommaDecimalWeight() {
        assertThat(service.parseWeight("30000,50")).isEqualByComparingTo("30000.50");
    }

    @Test
    void rejectNegativeWeight() {
        assertThatThrownBy(() -> service.parseWeight("-10"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectInvalidWeight() {
        assertThatThrownBy(() -> service.parseWeight("abc"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
