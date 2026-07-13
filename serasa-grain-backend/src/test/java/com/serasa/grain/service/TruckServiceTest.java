package com.serasa.grain.service;

import com.serasa.grain.domain.Truck;
import com.serasa.grain.dto.TruckRequest;
import com.serasa.grain.exception.BusinessException;
import com.serasa.grain.repository.TruckRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TruckServiceTest {

    @Mock
    private TruckRepository truckRepository;

    @InjectMocks
    private TruckService truckService;

    @Test
    void rejectNegativeTare() {
        assertThatThrownBy(() -> truckService.create(new TruckRequest("ABC1D23", new BigDecimal("-1"))))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectDuplicatePlate() {
        when(truckRepository.existsByPlate("ABC1D23")).thenReturn(true);
        assertThatThrownBy(() -> truckService.create(new TruckRequest("ABC1D23", new BigDecimal("5000"))))
                .isInstanceOf(BusinessException.class);
    }
}
