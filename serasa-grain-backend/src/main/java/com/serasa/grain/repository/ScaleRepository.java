package com.serasa.grain.repository;

import com.serasa.grain.domain.Scale;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ScaleRepository extends JpaRepository<Scale, Long> {

    Optional<Scale> findByExternalId(String externalId);

    List<Scale> findByActiveTrue();
}
