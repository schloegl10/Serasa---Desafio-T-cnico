package com.serasa.grain.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "weighing_records")
public class WeighingRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 10)
    private String plate;

    @Column(name = "gross_weight_kg", nullable = false, precision = 19, scale = 4)
    private BigDecimal grossWeightKg;

    @Column(name = "tare_kg", nullable = false, precision = 19, scale = 4)
    private BigDecimal tareKg;

    @Column(name = "net_weight_kg", nullable = false, precision = 19, scale = 4)
    private BigDecimal netWeightKg;

    @Column(name = "weighed_at", nullable = false)
    private Instant weighedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scale_id", nullable = false)
    private Scale scale;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "grain_type_id", nullable = false)
    private GrainType grainType;

    @Column(name = "load_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal loadCost;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transport_transaction_id")
    private TransportTransaction transportTransaction;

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

    public String getPlate() {
        return plate;
    }

    public void setPlate(String plate) {
        this.plate = plate;
    }

    public BigDecimal getGrossWeightKg() {
        return grossWeightKg;
    }

    public void setGrossWeightKg(BigDecimal grossWeightKg) {
        this.grossWeightKg = grossWeightKg;
    }

    public BigDecimal getTareKg() {
        return tareKg;
    }

    public void setTareKg(BigDecimal tareKg) {
        this.tareKg = tareKg;
    }

    public BigDecimal getNetWeightKg() {
        return netWeightKg;
    }

    public void setNetWeightKg(BigDecimal netWeightKg) {
        this.netWeightKg = netWeightKg;
    }

    public Instant getWeighedAt() {
        return weighedAt;
    }

    public void setWeighedAt(Instant weighedAt) {
        this.weighedAt = weighedAt;
    }

    public Scale getScale() {
        return scale;
    }

    public void setScale(Scale scale) {
        this.scale = scale;
    }

    public GrainType getGrainType() {
        return grainType;
    }

    public void setGrainType(GrainType grainType) {
        this.grainType = grainType;
    }

    public BigDecimal getLoadCost() {
        return loadCost;
    }

    public void setLoadCost(BigDecimal loadCost) {
        this.loadCost = loadCost;
    }

    public TransportTransaction getTransportTransaction() {
        return transportTransaction;
    }

    public void setTransportTransaction(TransportTransaction transportTransaction) {
        this.transportTransaction = transportTransaction;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
