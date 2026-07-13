CREATE TABLE branches (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(255) NOT NULL,
    city        VARCHAR(255) NOT NULL,
    state       VARCHAR(2)   NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE grain_types (
    id                      BIGSERIAL PRIMARY KEY,
    name                    VARCHAR(255) NOT NULL UNIQUE,
    purchase_price_per_ton  NUMERIC(19, 4) NOT NULL CHECK (purchase_price_per_ton > 0),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE trucks (
    id              BIGSERIAL PRIMARY KEY,
    plate           VARCHAR(10) NOT NULL UNIQUE,
    tare_weight_kg  NUMERIC(19, 4) NOT NULL CHECK (tare_weight_kg >= 0),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE scales (
    id           BIGSERIAL PRIMARY KEY,
    external_id  VARCHAR(100) NOT NULL UNIQUE,
    branch_id    BIGINT NOT NULL REFERENCES branches(id),
    name         VARCHAR(255) NOT NULL,
    api_key_hash VARCHAR(255) NOT NULL,
    active       BOOLEAN NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_scales_branch ON scales(branch_id);

CREATE TABLE transport_transactions (
    id            BIGSERIAL PRIMARY KEY,
    truck_id      BIGINT NOT NULL REFERENCES trucks(id),
    grain_type_id BIGINT NOT NULL REFERENCES grain_types(id),
    branch_id     BIGINT NOT NULL REFERENCES branches(id),
    status        VARCHAR(20) NOT NULL CHECK (status IN ('OPEN', 'COMPLETED')),
    started_at    TIMESTAMPTZ NOT NULL,
    completed_at  TIMESTAMPTZ,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_transport_truck_status ON transport_transactions(truck_id, status);

CREATE TABLE dock_stock (
    id            BIGSERIAL PRIMARY KEY,
    branch_id     BIGINT NOT NULL REFERENCES branches(id),
    grain_type_id BIGINT NOT NULL REFERENCES grain_types(id),
    quantity_tons NUMERIC(19, 4) NOT NULL DEFAULT 0 CHECK (quantity_tons >= 0),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (branch_id, grain_type_id)
);

CREATE TABLE weighing_records (
    id                        BIGSERIAL PRIMARY KEY,
    plate                     VARCHAR(10) NOT NULL,
    gross_weight_kg           NUMERIC(19, 4) NOT NULL,
    tare_kg                   NUMERIC(19, 4) NOT NULL,
    net_weight_kg             NUMERIC(19, 4) NOT NULL,
    weighed_at                TIMESTAMPTZ NOT NULL,
    scale_id                  BIGINT NOT NULL REFERENCES scales(id),
    grain_type_id             BIGINT NOT NULL REFERENCES grain_types(id),
    load_cost                 NUMERIC(19, 4) NOT NULL,
    transport_transaction_id  BIGINT REFERENCES transport_transactions(id),
    created_at                TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_weighing_scale ON weighing_records(scale_id);
CREATE INDEX idx_weighing_weighed_at ON weighing_records(weighed_at);
CREATE INDEX idx_weighing_plate ON weighing_records(plate);

CREATE TABLE idempotency_keys (
    id              BIGSERIAL PRIMARY KEY,
    idempotency_key VARCHAR(100) NOT NULL,
    scale_id        BIGINT NOT NULL REFERENCES scales(id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (idempotency_key, scale_id)
);

CREATE INDEX idx_idempotency_created ON idempotency_keys(created_at);
