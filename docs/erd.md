# Nook API — Entity Relationship Diagram

```mermaid
erDiagram
    users {
        UUID        id           PK
        VARCHAR     email        UK "NOT NULL"
        VARCHAR     password_hash   "NOT NULL"
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }

    devices {
        UUID        id         PK
        UUID        user_id    FK
        VARCHAR     name          "NOT NULL"
        VARCHAR     device_key UK  "NOT NULL"
        BOOLEAN     is_active     "DEFAULT TRUE"
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }

    sensor_data {
        UUID        id          PK
        UUID        device_id   FK
        TIMESTAMPTZ time           "NOT NULL (hypertable partition)"
        NUMERIC     temperature    "5,2"
        NUMERIC     humidity       "5,2"
        NUMERIC     co2            "7,2"
        TIMESTAMPTZ created_at
    }

    settings {
        UUID        id                   PK
        UUID        user_id              FK UK
        BOOLEAN     notification_enabled    "DEFAULT TRUE"
        VARCHAR     temperature_unit        "CELSIUS | FAHRENHEIT"
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }

    subscriptions {
        UUID        id         PK
        UUID        user_id    FK
        UUID        device_id  FK
        VARCHAR     plan          "FREE | BASIC | PRO"
        TIMESTAMPTZ expires_at
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }

    users     ||--o{ devices       : "owns"
    users     ||--||  settings      : "has"
    users     ||--o{ subscriptions : "has"
    devices   ||--o{ sensor_data   : "generates"
    devices   ||--o{ subscriptions : "covered by"
```

## Notes

- `sensor_data` is a TimescaleDB hypertable partitioned on `time`.
- `settings` is 1:1 with `users` (unique FK).
- `plan` values: `FREE` / `BASIC` / `PRO` — stored as VARCHAR for schema flexibility.
