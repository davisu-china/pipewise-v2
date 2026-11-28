-- 发件箱与 Webhook（32 章）

CREATE TABLE wf_event_outbox (
    id            BIGSERIAL PRIMARY KEY,
    event_id      VARCHAR(36) NOT NULL,
    instance_id   VARCHAR(40),
    event_type    VARCHAR(64) NOT NULL,
    payload       JSONB       NOT NULL DEFAULT '{}'::jsonb,
    status        VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempts      INT         NOT NULL DEFAULT 0,
    next_retry_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_error    TEXT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    sent_at       TIMESTAMPTZ
);
CREATE INDEX ix_outbox_pick ON wf_event_outbox (next_retry_at, id) WHERE status = 'PENDING';
CREATE INDEX ix_outbox_instance ON wf_event_outbox (instance_id, created_at DESC);

CREATE TABLE webhook_subscription (
    id          BIGSERIAL PRIMARY KEY,
    url         VARCHAR(500) NOT NULL,
    secret      VARCHAR(128) NOT NULL,
    event_types JSONB        NOT NULL DEFAULT '[]'::jsonb,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE webhook_delivery (
    id              BIGSERIAL PRIMARY KEY,
    subscription_id BIGINT       NOT NULL REFERENCES webhook_subscription(id) ON DELETE CASCADE,
    event_id        VARCHAR(36)  NOT NULL,
    url             VARCHAR(500) NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    attempts        INT          NOT NULL DEFAULT 0,
    last_error      TEXT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    delivered_at    TIMESTAMPTZ,
    UNIQUE (subscription_id, event_id)
);
