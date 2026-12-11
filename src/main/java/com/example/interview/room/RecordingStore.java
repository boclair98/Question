package com.example.interview.room;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class RecordingStore {
    static final Api.RecordingState EMPTY = new Api.RecordingState(0, null);
    static final int MAX_BYTES = 2 * 1024 * 1024;
    static final int MAX_DURATION_MS = 120_000;
    static final long OWNER_CAPACITY = 64L * 1024 * 1024;
    private static final String METADATA = "revision, clip_id, media_type, duration_ms, byte_count";
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate namedJdbc;

    RecordingStore(JdbcTemplate jdbc, NamedParameterJdbcTemplate namedJdbc) {
        this.jdbc = jdbc;
        this.namedJdbc = namedJdbc;
    }

    record Audio(String mediaType, byte[] bytes) {}

    Map<String, Api.RecordingState> states(List<String> answerIds) {
        if (answerIds.isEmpty()) return Map.of();
        return namedJdbc.query("select answer_id, " + METADATA + " from room_answer_recordings where answer_id in (:ids)",
                Map.of("ids", answerIds), rows -> {
                    Map<String, Api.RecordingState> states = new HashMap<>();
                    while (rows.next()) states.put(rows.getString("answer_id"), state(rows));
                    return states;
                });
    }

    Api.RecordingState state(String answerId) {
        return jdbc.query("select " + METADATA + " from room_answer_recordings where answer_id = ?",
                rows -> rows.next() ? state(rows) : EMPTY, answerId);
    }

    Optional<Audio> audio(String answerId, String clipId) {
        return jdbc.query("select media_type, audio_bytes from room_answer_recordings where answer_id = ? and clip_id = ?",
                rows -> rows.next() ? Optional.of(new Audio(rows.getString(1), rows.getBytes(2))) : Optional.empty(),
                answerId, clipId);
    }

    long bytesUsed(Actor actor) {
        String ownerFilter = actor.account() ? "o.account_id = ?" : "o.id = ? and o.account_id is null";
        Long bytes = jdbc.queryForObject("""
                select coalesce(sum(r.byte_count), 0)
                from room_answer_recordings r
                join room_practice_answers a on a.id = r.answer_id
                join room_practice_sessions s on s.id = a.session_id
                join room_owners o on o.id = s.owner_id
                where
                """ + ownerFilter, Long.class, actor.account() ? actor.accountId() : actor.ownerId());
        return bytes == null ? 0 : bytes;
    }

    // Callers serialize changes to the answer's recording on its parent session.
    Api.RecordingState save(String answerId, Api.RecordingState current, Api.RecordingClip clip, byte[] bytes) {
        long revision = current.revision() + 1;
        if (current.revision() == 0) {
            jdbc.update("""
                    insert into room_answer_recordings
                    (answer_id, revision, clip_id, media_type, duration_ms, byte_count, audio_bytes)
                    values (?, ?, ?, ?, ?, ?, ?)
                    """, answerId, revision, clip.id(), clip.mediaType(), clip.durationMs(), bytes.length, bytes);
        } else {
            jdbc.update("""
                    update room_answer_recordings
                    set revision = ?, clip_id = ?, media_type = ?, duration_ms = ?, byte_count = ?, audio_bytes = ?
                    where answer_id = ?
                    """, revision, clip.id(), clip.mediaType(), clip.durationMs(), bytes.length, bytes, answerId);
        }
        return new Api.RecordingState(revision, clip);
    }

    Api.RecordingState remove(String answerId, Api.RecordingState current) {
        // Retain the revision so a delayed upload cannot resurrect deleted audio.
        long revision = current.revision() + 1;
        jdbc.update("""
                update room_answer_recordings
                set revision = ?, clip_id = null, media_type = null, duration_ms = null, byte_count = 0, audio_bytes = null
                where answer_id = ?
                """, revision, answerId);
        return new Api.RecordingState(revision, null);
    }

    private static Api.RecordingState state(ResultSet row) throws SQLException {
        String id = row.getString("clip_id");
        Api.RecordingClip clip = id == null ? null : new Api.RecordingClip(
                id, row.getString("media_type"), row.getInt("duration_ms"), row.getInt("byte_count"));
        return new Api.RecordingState(row.getLong("revision"), clip);
    }
}
