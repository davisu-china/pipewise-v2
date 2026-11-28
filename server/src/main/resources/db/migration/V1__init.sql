-- PipeWise v2 · 初始结构
-- 约定：主键用 bigserial（实例 ID 用带前缀的字符串）；时间 TIMESTAMPTZ；JSON 字段 JSONB。

CREATE TABLE wf_definition (
    id           BIGSERIAL PRIMARY KEY,
    key          VARCHAR(128) NOT NULL UNIQUE,
    name         VARCHAR(200) NOT NULL,
    description  TEXT,
    draft_schema JSONB        NOT NULL,
    draft_rev    INT          NOT NULL DEFAULT 0,
    default_version INT,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE wf_definition_version (
    id           BIGSERIAL PRIMARY KEY,
    definition_id BIGINT      NOT NULL REFERENCES wf_definition(id),
    version      INT         NOT NULL,
    snapshot     JSONB       NOT NULL,
    content_hash CHAR(64)    NOT NULL,
    published_by VARCHAR(64) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (definition_id, version)
);

CREATE TABLE wf_instance (
    id             VARCHAR(40) PRIMARY KEY,
    definition_id  BIGINT       NOT NULL,
    definition_key VARCHAR(128) NOT NULL,
    version_id     BIGINT       NOT NULL,
    business_key   VARCHAR(128) NOT NULL,
    title          VARCHAR(300),
    initiator      VARCHAR(64)  NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    outcome        VARCHAR(32),
    round          INT          NOT NULL DEFAULT 1,
    step_count     INT          NOT NULL DEFAULT 0,
    incident_count INT          NOT NULL DEFAULT 0,
    ai_cost        NUMERIC(12,6) NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    ended_at       TIMESTAMPTZ,
    UNIQUE (definition_key, business_key)
);
CREATE INDEX ix_instance_status ON wf_instance (status, created_at DESC);

CREATE TABLE wf_token (
    id              BIGSERIAL PRIMARY KEY,
    instance_id     VARCHAR(40) NOT NULL,
    node_id         VARCHAR(64) NOT NULL,
    status          VARCHAR(16) NOT NULL,
    parent_token_id BIGINT,
    scope_id        BIGINT,
    branch_key      VARCHAR(64),
    round           INT          NOT NULL DEFAULT 1,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    consumed_at     TIMESTAMPTZ
);
CREATE INDEX ix_token_instance ON wf_token (instance_id, status);

CREATE TABLE wf_join_scope (
    id             BIGSERIAL PRIMARY KEY,
    instance_id    VARCHAR(40) NOT NULL,
    fork_node_id   VARCHAR(64) NOT NULL,
    join_node_id   VARCHAR(64) NOT NULL,
    parent_scope_id BIGINT,
    expected       INT         NOT NULL,
    arrived        INT         NOT NULL DEFAULT 0,
    status         VARCHAR(16) NOT NULL DEFAULT 'OPEN',
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_scope_instance ON wf_join_scope (instance_id, status);

CREATE TABLE wf_node_instance (
    id            BIGSERIAL PRIMARY KEY,
    instance_id   VARCHAR(40) NOT NULL,
    node_id       VARCHAR(64) NOT NULL,
    node_type     VARCHAR(32) NOT NULL,
    token_id      BIGINT,
    seq           INT         NOT NULL,
    status        VARCHAR(16) NOT NULL,
    outcome       VARCHAR(32),
    wait_kind     VARCHAR(16),
    output_json   JSONB,
    reason_code   VARCHAR(64),
    started_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    ended_at      TIMESTAMPTZ,
    UNIQUE (instance_id, node_id, seq)
);
CREATE INDEX ix_node_instance_token ON wf_node_instance (token_id);
CREATE INDEX ix_node_instance_wait  ON wf_node_instance (instance_id, status);

CREATE TABLE wf_job (
    id            BIGSERIAL PRIMARY KEY,
    lane          VARCHAR(16)  NOT NULL,
    job_type      VARCHAR(32)  NOT NULL,
    instance_id   VARCHAR(40),
    ref_id        BIGINT,
    payload       JSONB        NOT NULL DEFAULT '{}'::jsonb,
    status        VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    priority      SMALLINT     NOT NULL DEFAULT 100,
    available_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    lease_until   TIMESTAMPTZ,
    worker_id     VARCHAR(64),
    attempts      INT          NOT NULL DEFAULT 0,
    max_attempts  INT          NOT NULL DEFAULT 8,
    last_error    TEXT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_job_pick ON wf_job (lane, priority, available_at, id) WHERE status = 'PENDING';
CREATE INDEX ix_job_instance ON wf_job (instance_id, status);

CREATE TABLE wf_variable (
    id          BIGSERIAL PRIMARY KEY,
    instance_id VARCHAR(40)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    value_json  JSONB,
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (instance_id, name)
);

CREATE TABLE wf_variable_log (
    id          BIGSERIAL PRIMARY KEY,
    instance_id VARCHAR(40)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    old_value   JSONB,
    new_value   JSONB,
    source_node VARCHAR(64),
    actor       VARCHAR(64),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE wf_sign_session (
    id               BIGSERIAL PRIMARY KEY,
    instance_id      VARCHAR(40) NOT NULL,
    node_instance_id BIGINT      NOT NULL,
    node_id          VARCHAR(64) NOT NULL,
    mode             VARCHAR(16) NOT NULL,      -- ANY | ALL | RACE
    style            VARCHAR(16) NOT NULL,      -- PARALLEL | SERIAL
    expected         INT         NOT NULL,
    approved         INT         NOT NULL DEFAULT 0,
    rejected         INT         NOT NULL DEFAULT 0,
    status           VARCHAR(16) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    ended_at         TIMESTAMPTZ
);

CREATE TABLE wf_task (
    id               BIGSERIAL PRIMARY KEY,
    instance_id      VARCHAR(40) NOT NULL,
    node_instance_id BIGINT      NOT NULL,
    node_id          VARCHAR(64) NOT NULL,
    sign_session_id  BIGINT,
    task_kind        VARCHAR(16) NOT NULL DEFAULT 'HUMAN',
    assignee         VARCHAR(64) NOT NULL,
    title            VARCHAR(300),
    status           VARCHAR(16) NOT NULL,
    verdict          VARCHAR(16),
    comment          TEXT,
    form_data        JSONB,
    ai_output        JSONB,
    review           VARCHAR(16),
    version          INT         NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at     TIMESTAMPTZ
);
CREATE INDEX ix_task_assignee ON wf_task (assignee, status, created_at DESC);
CREATE INDEX ix_task_instance ON wf_task (instance_id);

CREATE TABLE wf_incident (
    id               BIGSERIAL PRIMARY KEY,
    instance_id      VARCHAR(40) NOT NULL,
    node_instance_id BIGINT,
    job_id           BIGINT,
    type             VARCHAR(32) NOT NULL,
    detail           JSONB       NOT NULL DEFAULT '{}'::jsonb,
    status           VARCHAR(16) NOT NULL DEFAULT 'OPEN',
    resolution       VARCHAR(32),
    resolved_by      VARCHAR(64),
    resolved_at      TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_incident_open ON wf_incident (created_at DESC) WHERE status = 'OPEN';

CREATE TABLE wf_audit_log (
    id          BIGSERIAL PRIMARY KEY,
    instance_id VARCHAR(40),
    action      VARCHAR(64) NOT NULL,
    actor       VARCHAR(64),
    detail      JSONB,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_instance ON wf_audit_log (instance_id, created_at);

CREATE TABLE wf_form_data (
    id               BIGSERIAL PRIMARY KEY,
    instance_id      VARCHAR(40) NOT NULL,
    node_instance_id BIGINT      NOT NULL,
    data             JSONB       NOT NULL,
    submitted_by     VARCHAR(64) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE ai_agent (
    id          BIGSERIAL PRIMARY KEY,
    key         VARCHAR(128) NOT NULL UNIQUE,
    name        VARCHAR(200) NOT NULL,
    type        VARCHAR(16)  NOT NULL,
    description TEXT,
    draft_spec  JSONB        NOT NULL,
    draft_rev   INT          NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE ai_agent_version (
    id           BIGSERIAL PRIMARY KEY,
    agent_id     BIGINT      NOT NULL REFERENCES ai_agent(id),
    version      INT         NOT NULL,
    spec         JSONB       NOT NULL,
    content_hash CHAR(64)    NOT NULL,
    status       VARCHAR(16) NOT NULL,
    created_by   VARCHAR(64) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (agent_id, version)
);

CREATE TABLE ai_agent_run (
    id               BIGSERIAL PRIMARY KEY,
    source           VARCHAR(16)  NOT NULL,
    agent_version_id BIGINT,
    instance_id      VARCHAR(40),
    node_instance_id BIGINT,
    model            VARCHAR(128),
    status           VARCHAR(16)  NOT NULL,
    input_json       JSONB,
    output_json      JSONB,
    confidence       NUMERIC(5,4),
    error_code       VARCHAR(64),
    error_detail     TEXT,
    input_tokens     INT,
    output_tokens    INT,
    cost             NUMERIC(12,6),
    latency_ms       INT,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_run_instance ON ai_agent_run (instance_id, created_at);
CREATE INDEX ix_run_agent ON ai_agent_run (agent_version_id, created_at DESC);
