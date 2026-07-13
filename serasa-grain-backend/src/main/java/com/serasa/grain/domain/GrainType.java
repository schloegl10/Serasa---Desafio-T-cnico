package com.serasa.grain.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "grain_types")
public class GrainType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(name = "purchase_price_per_ton", nullable = false, precision = 19, scale = 4)
    private BigDecimal purchasePricePerTon;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BigDecimal getPurchasePricePerTon() {
        return purchasePricePerTon;
    }

    public void setPurchasePricePerTon(BigDecimal purchasePricePerTon) {
        this.purchasePricePerTon = purchasePricePerTon;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
