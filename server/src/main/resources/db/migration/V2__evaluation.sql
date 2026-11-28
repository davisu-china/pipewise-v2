-- 评测：数据集 / 样本 / 运行 / 逐样本结果（12 章）

CREATE TABLE ai_eval_dataset (
    id         BIGSERIAL PRIMARY KEY,
    agent_key  VARCHAR(128) NOT NULL,
    name       VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_eval_dataset_agent ON ai_eval_dataset (agent_key);

CREATE TABLE ai_eval_case (
    id           BIGSERIAL PRIMARY KEY,
    dataset_id   BIGINT      NOT NULL REFERENCES ai_eval_dataset(id) ON DELETE CASCADE,
    input_json   JSONB       NOT NULL,
    expected_json JSONB      NOT NULL DEFAULT '{}'::jsonb,
    tags         TEXT[]      NOT NULL DEFAULT '{}',
    source       VARCHAR(16) NOT NULL DEFAULT 'manual',
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_eval_case_dataset ON ai_eval_case (dataset_id);

CREATE TABLE ai_eval_run (
    id               BIGSERIAL PRIMARY KEY,
    agent_key        VARCHAR(128) NOT NULL,
    agent_version_id BIGINT,
    spec             JSONB        NOT NULL,
    spec_hash        CHAR(64)     NOT NULL,
    dataset_id       BIGINT       NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    total            INT          NOT NULL,
    done             INT          NOT NULL DEFAULT 0,
    metrics          JSONB,
    gate_result      JSONB,
    created_by       VARCHAR(64),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    ended_at         TIMESTAMPTZ
);
CREATE INDEX ix_eval_run_agent ON ai_eval_run (agent_key, created_at DESC);

CREATE TABLE ai_eval_result (
    id          BIGSERIAL PRIMARY KEY,
    run_id      BIGINT      NOT NULL REFERENCES ai_eval_run(id) ON DELETE CASCADE,
    case_id     BIGINT      NOT NULL,
    status      VARCHAR(16) NOT NULL,
    output_json JSONB,
    scores      JSONB,
    passed      BOOLEAN,
    latency_ms  INT,
    error       TEXT
);
CREATE INDEX ix_eval_result_run ON ai_eval_result (run_id);

-- 发布门禁结论附在版本上
ALTER TABLE ai_agent_version ADD COLUMN gate_status VARCHAR(24) NOT NULL DEFAULT 'UNEVALUATED';
ALTER TABLE ai_agent_version ADD COLUMN waive_reason TEXT;
