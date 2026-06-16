CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

CREATE TABLE users (
    id            UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE devices (
    id         UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id    UUID        NOT NULL REFERENCES users(id),
    name       VARCHAR(100) NOT NULL,
    device_key VARCHAR(255) NOT NULL UNIQUE,
    is_active  BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_devices_user_id ON devices(user_id);

-- TimescaleDB hypertable: partition key(time) must be part of every unique index
CREATE TABLE sensor_data (
    id          UUID        NOT NULL DEFAULT uuid_generate_v4(),
    device_id   UUID        NOT NULL REFERENCES devices(id),
    time        TIMESTAMPTZ NOT NULL,
    temperature NUMERIC(5,2),
    humidity    NUMERIC(5,2),
    co2         NUMERIC(7,2),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (time, id)
);

SELECT create_hypertable('sensor_data', 'time');

CREATE INDEX idx_sensor_data_device_time ON sensor_data(device_id, time DESC);

CREATE TABLE settings (
    id                   UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id              UUID        NOT NULL UNIQUE REFERENCES users(id),
    notification_enabled BOOLEAN     NOT NULL DEFAULT TRUE,
    temperature_unit     VARCHAR(10) NOT NULL DEFAULT 'CELSIUS',
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE subscriptions (
    id         UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id    UUID        NOT NULL REFERENCES users(id),
    device_id  UUID        NOT NULL REFERENCES devices(id),
    plan       VARCHAR(20) NOT NULL DEFAULT 'FREE',
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_subscriptions_user_id ON subscriptions(user_id);
