CREATE TABLE room_answer_recordings (
    answer_id VARCHAR(36) PRIMARY KEY REFERENCES room_practice_answers(id) ON DELETE CASCADE,
    revision BIGINT NOT NULL CHECK (revision > 0),
    clip_id VARCHAR(36),
    media_type VARCHAR(16),
    duration_ms INTEGER,
    byte_count INTEGER NOT NULL,
    audio_bytes BYTEA,
    CONSTRAINT ck_room_recording_state CHECK (
        (clip_id IS NULL AND media_type IS NULL AND duration_ms IS NULL AND byte_count = 0 AND audio_bytes IS NULL)
        OR (clip_id IS NOT NULL AND media_type IS NOT NULL AND media_type IN ('audio/webm', 'audio/mp4', 'audio/ogg')
            AND duration_ms IS NOT NULL AND duration_ms BETWEEN 1 AND 120000
            AND audio_bytes IS NOT NULL AND byte_count BETWEEN 1 AND 2097152 AND byte_count = OCTET_LENGTH(audio_bytes))
    )
);
