package com.example.interview.room;

import java.sql.*;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SelectedCountMigrationTests {
    @Test void v3WidensSelectedCountsWithoutLosingV2RecordsOrOtherConstraints() throws Exception {
        String url = "jdbc:h2:mem:migration-" + UUID.randomUUID()
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
        verifyMigration(url, "sa", "", "public");
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "QUESTION_TEST_PG_MIGRATION_URL", matches = "jdbc:postgresql:.*")
    void v3DistinguishesPostgresqlChecksFromNotNullConstraints() throws Exception {
        String url = System.getenv("QUESTION_TEST_PG_MIGRATION_URL");
        String user = System.getenv("QUESTION_TEST_PG_MIGRATION_USER");
        String password = System.getenv().getOrDefault("QUESTION_TEST_PG_MIGRATION_PASSWORD", "");
        String schema = "question_migration_" + UUID.randomUUID().toString().replace("-", "");
        try {
            verifyMigration(url, user, password, schema);
        } finally {
            try (Connection connection = DriverManager.getConnection(url, user, password);
                 Statement statement = connection.createStatement()) {
                statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            }
        }
    }

    private void verifyMigration(String url, String user, String password, String schema) throws Exception {
        Flyway.configure().dataSource(url, user, password).locations("classpath:db/migration").defaultSchema(schema)
                .target(MigrationVersion.fromVersion("2")).load().migrate();
        try (Connection connection = DriverManager.getConnection(url, user, password)) {
            connection.setSchema(schema);
            try (Statement statement = connection.createStatement()) {
                statement.execute("INSERT INTO room_job_groups(id,name,sort_order) VALUES ('migration-group','migration',0)");
                statement.execute("INSERT INTO room_jobs(id,name,group_id,description,tags,sort_order) VALUES ('migration-role','migration','migration-group','migration','[]',0)");
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO room_owners(id,created_at,last_seen_at) VALUES ('migration-owner',?,?)")) {
                statement.setTimestamp(1, Timestamp.from(Instant.now())); statement.setTimestamp(2, Timestamp.from(Instant.now())); statement.executeUpdate();
            }
            insertSession(connection, "old-session", 3, 10);
            try (Statement statement = connection.createStatement()) {
                statement.execute("""
                        INSERT INTO room_practice_answers(id,session_id,position_index,question_id,question_snapshot,
                            answer_text,self_rating,elapsed_seconds,status,version)
                        VALUES ('old-answer','old-session',0,'deleted-original',
                          '{"id":"deleted-original","jobId":"migration-role","type":"technical","difficulty":"basic","prompt":"Stored original question","intent":"Stored guide","answerGuide":[],"followUps":[],"tags":[],"source":"curated","bookmarked":false,"owned":false,"version":0,"createdAt":"2026-12-10T00:00:00Z"}',
                          'preserve this answer','again',42,'draft',0)
                        """);
            }
            assertThatThrownBy(() -> insertSession(connection, "before-single", 1, 10)).isInstanceOf(SQLException.class);
        }
        var result = Flyway.configure().dataSource(url, user, password).locations("classpath:db/migration").defaultSchema(schema)
                .target(MigrationVersion.fromVersion("3")).load().migrate();
        assertThat(result.migrationsExecuted).isEqualTo(1);
        try (Connection connection = DriverManager.getConnection(url, user, password)) {
            connection.setSchema(schema);
            try (Statement statement = connection.createStatement(); ResultSet row = statement.executeQuery(
                    "SELECT a.answer_text,a.question_snapshot,s.requested_count FROM room_practice_answers a JOIN room_practice_sessions s ON s.id=a.session_id WHERE a.id='old-answer'")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getString(1)).isEqualTo("preserve this answer");
                assertThat(row.getString(2)).contains("Stored original question");
                assertThat(row.getInt(3)).isEqualTo(3);
            }
            insertSession(connection, "new-single", 1, 10);
            insertSession(connection, "new-two", 2, 10);
            assertThatThrownBy(() -> insertSession(connection, "invalid-null", null, 10)).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertSession(connection, "invalid-zero", 0, 10)).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertSession(connection, "invalid-eleven", 11, 10)).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertSession(connection, "invalid-read", 1, 5)).isInstanceOf(SQLException.class);
        }
    }

    private void insertSession(Connection connection, String id, Integer requestedCount, int readSeconds) throws SQLException {
        String sql = """
                INSERT INTO room_practice_sessions(id,owner_id,request_id,request_fingerprint,job_id,job_name,
                  session_type,difficulty,mode,read_seconds,answer_seconds,requested_count,question_count,
                  answered_count,skipped_count,practice_seconds,status,created_at,updated_at,version)
                VALUES (?,'migration-owner',?,?,'migration-role','migration','mixed','all','free',?,60,?,1,0,0,0,'active',?,?,0)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, id); statement.setString(2, UUID.randomUUID().toString()); statement.setString(3, "a".repeat(64));
            statement.setInt(4, readSeconds); statement.setObject(5, requestedCount, Types.INTEGER);
            statement.setTimestamp(6, Timestamp.from(Instant.now())); statement.setTimestamp(7, Timestamp.from(Instant.now()));
            statement.executeUpdate();
        }
    }
}
