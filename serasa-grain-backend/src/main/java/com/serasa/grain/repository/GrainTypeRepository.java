package com.serasa.grain.repository;

import com.serasa.grain.domain.GrainType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface GrainTypeRepository extends JpaRepository<GrainType, Long> {

    Optional<GrainType> findByName(String name);
}
