CREATE TABLE evaluation_events (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    environment_id UUID NOT NULL REFERENCES environments(id),
    flag_key VARCHAR(100) NOT NULL,
    user_key VARCHAR(255) NOT NULL,
    variation VARCHAR(100) NOT NULL,
    reason VARCHAR(100) NOT NULL,
    evaluated_at TIMESTAMPTZ NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_evaluation_events_environment_time
    ON evaluation_events(environment_id, evaluated_at);

CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    payload TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);

CREATE INDEX idx_outbox_events_unpublished
    ON outbox_events(created_at) WHERE published_at IS NULL;
