package db.migration;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/** V1 used an unnamed CHECK; its generated name differs between H2 and PostgreSQL. */
public class V3__selected_question_counts extends BaseJavaMigration {
    private record Check(String tableSchema, String tableName, String name, String clause) {}

    private static final String H2_CHECKS = """
            SELECT tc.table_schema, tc.table_name, tc.constraint_name, cc.check_clause
            FROM information_schema.table_constraints tc
            JOIN information_schema.check_constraints cc
              ON tc.constraint_catalog = cc.constraint_catalog
             AND tc.constraint_schema = cc.constraint_schema
             AND tc.constraint_name = cc.constraint_name
            WHERE tc.table_schema = ? AND LOWER(tc.table_name) = 'room_practice_sessions'
              AND tc.constraint_type = 'CHECK'
            """;

    // PostgreSQL's information_schema can expose NOT NULL as CHECK.
    private static final String POSTGRES_CHECKS = """
            SELECT n.nspname, t.relname, c.conname, pg_catalog.pg_get_constraintdef(c.oid)
            FROM pg_catalog.pg_constraint c
            JOIN pg_catalog.pg_class t ON t.oid = c.conrelid
            JOIN pg_catalog.pg_namespace n ON n.oid = t.relnamespace
            JOIN pg_catalog.pg_attribute a ON a.attrelid = t.oid AND a.attname = 'requested_count'
            WHERE n.nspname = ? AND t.relname = 'room_practice_sessions'
              AND c.contype = 'c' AND c.conkey = ARRAY[a.attnum]
            """;

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        String schema = connection.getSchema();
        List<Check> matches = new ArrayList<>();
        String sql = "PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())
                ? POSTGRES_CHECKS : H2_CHECKS;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, schema);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    String clause = rows.getString(4);
                    if (clause != null && clause.toLowerCase(Locale.ROOT).contains("requested_count"))
                        matches.add(new Check(rows.getString(1), rows.getString(2), rows.getString(3), clause));
                }
            }
        }
        if (matches.size() != 1)
            throw new SQLException("Expected exactly one requested_count CHECK before migration V3");
        Check check = matches.get(0);
        String table = quote(check.tableSchema()) + "." + quote(check.tableName());
        // First add the broader constraint, then remove the old one. Existing records remain valid throughout.
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + table + " ADD CONSTRAINT " + quote("ck_room_requested_count_range")
                    + " CHECK (requested_count BETWEEN 1 AND 10)");
            statement.execute("ALTER TABLE " + table + " DROP CONSTRAINT " + quote(check.name()));
            statement.execute("CREATE INDEX idx_room_answer_review ON " + quote(check.tableSchema())
                    + "." + quote("room_practice_answers") + " (question_id, session_id, status, self_rating)");
        }
    }
    private String quote(String value) { return "\"" + value.replace("\"", "\"\"") + "\""; }
}
