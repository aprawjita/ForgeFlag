CREATE TABLE experiments (
    id UUID PRIMARY KEY,
    flag_id UUID NOT NULL REFERENCES feature_flags(id),
    hypothesis TEXT,
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    primary_metric VARCHAR(100) NOT NULL,
    start_at TIMESTAMPTZ,
    end_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE conversion_events (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    experiment_id UUID NOT NULL REFERENCES experiments(id),
    subject_key_hash VARCHAR(64) NOT NULL,
    metric_key VARCHAR(100) NOT NULL,
    value NUMERIC NOT NULL,
    timestamp TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_conversion_experiment ON conversion_events(experiment_id, timestamp);
