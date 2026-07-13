package com.serasa.grain.repository;

import com.serasa.grain.domain.Truck;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TruckRepository extends JpaRepository<Truck, Long> {

    Optional<Truck> findByPlate(String plate);

    boolean existsByPlate(String plate);
}
