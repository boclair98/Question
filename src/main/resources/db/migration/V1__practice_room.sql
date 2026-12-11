CREATE TABLE room_accounts (
    id VARCHAR(36) PRIMARY KEY,
    name VARCHAR(40) NOT NULL,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    preferred_job VARCHAR(80),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE room_owners (
    id VARCHAR(36) PRIMARY KEY,
    account_id VARCHAR(36) REFERENCES room_accounts(id) ON DELETE CASCADE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_seen_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_room_owner_account ON room_owners(account_id);
CREATE INDEX idx_room_guest_expiry ON room_owners(last_seen_at, account_id);

CREATE TABLE room_job_groups (
    id VARCHAR(80) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    sort_order INTEGER NOT NULL
);
CREATE TABLE room_jobs (
    id VARCHAR(80) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    group_id VARCHAR(80) NOT NULL REFERENCES room_job_groups(id),
    description VARCHAR(2000) NOT NULL,
    tags TEXT NOT NULL,
    sort_order INTEGER NOT NULL
);
CREATE TABLE room_catalog_metadata (
    id VARCHAR(30) PRIMARY KEY,
    catalog_version VARCHAR(80) NOT NULL
);

CREATE TABLE room_questions (
    id VARCHAR(80) PRIMARY KEY,
    job_id VARCHAR(80) REFERENCES room_jobs(id),
    question_type VARCHAR(20) NOT NULL CHECK (question_type IN ('technical', 'personality')),
    difficulty VARCHAR(20) NOT NULL CHECK (difficulty IN ('basic', 'intermediate', 'advanced')),
    prompt VARCHAR(2000) NOT NULL,
    intent VARCHAR(2000) NOT NULL,
    answer_guide TEXT NOT NULL,
    follow_ups TEXT NOT NULL,
    tags TEXT NOT NULL,
    source VARCHAR(20) NOT NULL CHECK (source IN ('curated', 'personal')),
    owner_id VARCHAR(36) REFERENCES room_accounts(id) ON DELETE CASCADE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_room_question_owner CHECK (
        (source = 'curated' AND owner_id IS NULL) OR (source = 'personal' AND owner_id IS NOT NULL)
    )
);
CREATE INDEX idx_room_question_filter ON room_questions(job_id, question_type, difficulty);
CREATE INDEX idx_room_question_owner ON room_questions(owner_id, created_at);

CREATE TABLE room_bookmarks (
    id VARCHAR(36) PRIMARY KEY,
    account_id VARCHAR(36) NOT NULL REFERENCES room_accounts(id) ON DELETE CASCADE,
    question_id VARCHAR(80) NOT NULL REFERENCES room_questions(id) ON DELETE CASCADE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_room_bookmark UNIQUE (account_id, question_id)
);

CREATE TABLE room_practice_sessions (
    id VARCHAR(36) PRIMARY KEY,
    owner_id VARCHAR(36) NOT NULL REFERENCES room_owners(id) ON DELETE CASCADE,
    request_id VARCHAR(36) NOT NULL,
    request_fingerprint VARCHAR(64) NOT NULL,
    job_id VARCHAR(80) NOT NULL REFERENCES room_jobs(id),
    job_name VARCHAR(100) NOT NULL,
    session_type VARCHAR(20) NOT NULL CHECK (session_type IN ('mixed', 'technical', 'personality')),
    difficulty VARCHAR(20) NOT NULL CHECK (difficulty IN ('all', 'basic', 'intermediate', 'advanced')),
    mode VARCHAR(10) NOT NULL CHECK (mode IN ('timed', 'free')),
    read_seconds INTEGER NOT NULL CHECK (read_seconds IN (0, 10, 20)),
    answer_seconds INTEGER NOT NULL CHECK (answer_seconds IN (30, 60, 90, 120)),
    requested_count INTEGER NOT NULL CHECK (requested_count IN (3, 5, 10)),
    question_count INTEGER NOT NULL CHECK (question_count BETWEEN 1 AND 10),
    answered_count INTEGER NOT NULL DEFAULT 0 CHECK (answered_count BETWEEN 0 AND 10),
    skipped_count INTEGER NOT NULL DEFAULT 0 CHECK (skipped_count BETWEEN 0 AND 10),
    practice_seconds BIGINT NOT NULL DEFAULT 0 CHECK (practice_seconds >= 0),
    status VARCHAR(20) NOT NULL CHECK (status IN ('active', 'completed', 'abandoned')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_room_creation UNIQUE (owner_id, request_id),
    CONSTRAINT ck_room_completion CHECK ((status = 'completed' AND completed_at IS NOT NULL) OR (status <> 'completed' AND completed_at IS NULL)),
    CONSTRAINT ck_room_session_counts CHECK (answered_count + skipped_count <= question_count)
);
CREATE INDEX idx_room_history ON room_practice_sessions(owner_id, created_at DESC, id);
CREATE INDEX idx_room_history_status ON room_practice_sessions(owner_id, status, completed_at);

CREATE TABLE room_practice_answers (
    id VARCHAR(36) PRIMARY KEY,
    session_id VARCHAR(36) NOT NULL REFERENCES room_practice_sessions(id) ON DELETE CASCADE,
    position_index INTEGER NOT NULL CHECK (position_index BETWEEN 0 AND 9),
    question_id VARCHAR(80) NOT NULL,
    question_snapshot TEXT NOT NULL,
    answer_text TEXT NOT NULL,
    self_rating VARCHAR(20) NOT NULL CHECK (self_rating IN ('unrated', 'again', 'okay', 'confident')),
    elapsed_seconds INTEGER NOT NULL CHECK (elapsed_seconds BETWEEN 0 AND 3600),
    status VARCHAR(20) NOT NULL CHECK (status IN ('draft', 'answered', 'skipped')),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_room_answer_position UNIQUE (session_id, position_index),
    CONSTRAINT uq_room_session_question UNIQUE (session_id, question_id)
);

-- Spring Session JDBC keeps the HTTP ownership/authentication session across restarts.
CREATE TABLE SPRING_SESSION (
    PRIMARY_ID CHAR(36) NOT NULL PRIMARY KEY,
    SESSION_ID CHAR(36) NOT NULL,
    CREATION_TIME BIGINT NOT NULL,
    LAST_ACCESS_TIME BIGINT NOT NULL,
    MAX_INACTIVE_INTERVAL INTEGER NOT NULL,
    EXPIRY_TIME BIGINT NOT NULL,
    PRINCIPAL_NAME VARCHAR(100)
);
CREATE UNIQUE INDEX SPRING_SESSION_IX1 ON SPRING_SESSION (SESSION_ID);
CREATE INDEX SPRING_SESSION_IX2 ON SPRING_SESSION (EXPIRY_TIME);
CREATE INDEX SPRING_SESSION_IX3 ON SPRING_SESSION (PRINCIPAL_NAME);
CREATE TABLE SPRING_SESSION_ATTRIBUTES (
    SESSION_PRIMARY_ID CHAR(36) NOT NULL REFERENCES SPRING_SESSION(PRIMARY_ID) ON DELETE CASCADE,
    ATTRIBUTE_NAME VARCHAR(200) NOT NULL,
    ATTRIBUTE_BYTES BYTEA NOT NULL,
    PRIMARY KEY (SESSION_PRIMARY_ID, ATTRIBUTE_NAME)
);
