-- 用户与登录（11 章权限矩阵的落地版本）
CREATE TABLE sys_user (
    id            BIGSERIAL PRIMARY KEY,
    username      VARCHAR(64)  NOT NULL UNIQUE,
    password_hash VARCHAR(128) NOT NULL,
    salt          VARCHAR(64)  NOT NULL,
    display_name  VARCHAR(100) NOT NULL,
    roles         VARCHAR(200) NOT NULL DEFAULT 'VIEWER',
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- 知识库（13 章 MVP）
CREATE TABLE kb_base (
    id          BIGSERIAL PRIMARY KEY,
    key         VARCHAR(128) NOT NULL UNIQUE,
    name        VARCHAR(200) NOT NULL,
    description TEXT,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE kb_document (
    id         BIGSERIAL PRIMARY KEY,
    kb_id      BIGINT      NOT NULL REFERENCES kb_base(id) ON DELETE CASCADE,
    title      VARCHAR(300) NOT NULL,
    content    TEXT        NOT NULL,
    status     VARCHAR(16) NOT NULL DEFAULT 'READY',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE kb_chunk (
    id      BIGSERIAL PRIMARY KEY,
    kb_id   BIGINT NOT NULL,
    doc_id  BIGINT NOT NULL,
    seq     INT    NOT NULL,
    title   VARCHAR(300) NOT NULL,
    text    TEXT NOT NULL,
    tokens  INT NOT NULL DEFAULT 0
);
CREATE INDEX ix_kb_chunk_kb ON kb_chunk (kb_id);
