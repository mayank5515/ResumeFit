-- ResumeFit initial schema.
-- Every table has created_at; every table except users is scoped by user_id.

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(320) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name  VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
-- Emails are stored lower-cased by the application; the unique index enforces it at DB level too.
CREATE UNIQUE INDEX ux_users_email ON users (lower(email));

CREATE TABLE resumes (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    file_name   VARCHAR(255) NOT NULL,
    raw_text    TEXT         NOT NULL,
    parsed_json JSONB,
    embedding   vector(1536),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_resumes_user ON resumes (user_id, created_at DESC);

CREATE TABLE job_descriptions (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    company     VARCHAR(200) NOT NULL,
    role        VARCHAR(200) NOT NULL,
    raw_text    TEXT         NOT NULL,
    parsed_json JSONB,
    embedding   vector(1536),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_jds_user ON job_descriptions (user_id, created_at DESC);

CREATE TABLE analyses (
    id               BIGSERIAL PRIMARY KEY,
    user_id          BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    resume_id        BIGINT       NOT NULL REFERENCES resumes (id) ON DELETE CASCADE,
    jd_id            BIGINT       NOT NULL REFERENCES job_descriptions (id) ON DELETE CASCADE,
    score            NUMERIC(5, 2) NOT NULL CHECK (score BETWEEN 0 AND 100),
    embedding_score  NUMERIC(5, 2) NOT NULL CHECK (embedding_score BETWEEN 0 AND 100),
    llm_score        NUMERIC(5, 2) NOT NULL CHECK (llm_score BETWEEN 0 AND 100),
    matched_json     JSONB        NOT NULL DEFAULT '[]'::jsonb,
    missing_json     JSONB        NOT NULL DEFAULT '[]'::jsonb,
    weak_json        JSONB        NOT NULL DEFAULT '[]'::jsonb,
    suggestions_json JSONB,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_analyses_user ON analyses (user_id, created_at DESC);
CREATE INDEX ix_analyses_resume_jd ON analyses (resume_id, jd_id);

CREATE TABLE resume_versions (
    id                BIGSERIAL PRIMARY KEY,
    user_id           BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    resume_id         BIGINT       NOT NULL REFERENCES resumes (id) ON DELETE CASCADE,
    jd_id             BIGINT       REFERENCES job_descriptions (id) ON DELETE SET NULL,
    label             VARCHAR(100) NOT NULL,
    content_json      JSONB        NOT NULL,
    parent_version_id BIGINT       REFERENCES resume_versions (id) ON DELETE SET NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_versions_user ON resume_versions (user_id, created_at DESC);
CREATE INDEX ix_versions_resume_jd ON resume_versions (resume_id, jd_id);

CREATE TABLE market_reports (
    id                   BIGSERIAL PRIMARY KEY,
    user_id              BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    resume_id            BIGINT      REFERENCES resumes (id) ON DELETE SET NULL,
    jd_ids               BIGINT[]    NOT NULL,
    skill_frequency_json JSONB       NOT NULL,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_market_jd_count CHECK (cardinality(jd_ids) BETWEEN 3 AND 10)
);
CREATE INDEX ix_market_user ON market_reports (user_id, created_at DESC);
