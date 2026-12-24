package com.gonggugonggu.migration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class UpdatedAtMigrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @Test
    void backfillsUpdatedAtForExistingRows() throws Exception {
        Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .target(MigrationVersion.fromVersion("1"))
                .load()
                .migrate();

        LocalDateTime originalTime = LocalDateTime.of(2026, 1, 1, 12, 30);
        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            long memberId;
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO members (email, password_hash, role, point_balance, created_at) "
                            + "VALUES ('legacy@example.com', 'hash', 'MEMBER', 3000, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                insert.setObject(1, originalTime);
                insert.executeUpdate();
                try (ResultSet keys = insert.getGeneratedKeys()) {
                    assertThat(keys.next()).isTrue();
                    memberId = keys.getLong(1);
                }
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO point_transactions (member_id, event_key, type, amount, created_at) "
                            + "VALUES (?, 'signup-bonus:legacy', 'SIGNUP_BONUS', 3000, ?)")) {
                insert.setLong(1, memberId);
                insert.setObject(2, originalTime);
                insert.executeUpdate();
            }
        }

        Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .load()
                .migrate();

        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            assertBackfilled(connection, "members", originalTime);
            assertBackfilled(connection, "point_transactions", originalTime);
        }
    }

    private void assertBackfilled(Connection connection, String table, LocalDateTime originalTime) throws Exception {
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT created_at, updated_at FROM " + table)) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getObject("created_at", LocalDateTime.class)).isEqualTo(originalTime);
            assertThat(rows.getObject("updated_at", LocalDateTime.class)).isEqualTo(originalTime);
            assertThat(rows.next()).isFalse();
        }
    }
}
