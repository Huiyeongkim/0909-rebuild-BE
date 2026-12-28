package com.gonggugonggu.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.sql.DriverManager;
import java.sql.SQLException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class DirectSaleMigrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @Test
    void existingGroupOrdersAndNotificationsKeepTheirHistory() throws Exception {
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .target("18").load().migrate();
        try (var connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             var sql = connection.createStatement()) {
            sql.executeUpdate("""
                INSERT INTO members (id, email, password_hash, role, point_balance, created_at, updated_at)
                VALUES (1, 'migration@example.com', 'test-hash', 'OPERATOR', 3000, NOW(6), NOW(6))
                """);
            sql.executeUpdate("""
                INSERT INTO products (id, owner_id, name, description, category, regular_price, created_at, updated_at)
                VALUES (1, 1, '기존 상품', '설명', '생활', 2000, NOW(6), NOW(6))
                """);
            sql.executeUpdate("""
                INSERT INTO product_images (id, product_id, kind, mime_type, size_bytes, content, created_at, updated_at)
                VALUES (31, 1, 'THUMBNAIL', 'image/png', 1, X'00', NOW(6), NOW(6))
                """);
            sql.executeUpdate("""
                INSERT INTO group_buys (id, product_id, title, unit_price, target_quantity, max_quantity,
                    starts_at, ends_at, status, created_at, updated_at)
                VALUES (1, 1, '기존 공구', 1000, 1, 10, NOW(6), NOW(6), 'SUCCEEDED', NOW(6), NOW(6))
                """);
            sql.executeUpdate("""
                INSERT INTO orders (id, member_id, group_buy_id, idempotency_key, toss_order_id, address_id,
                    product_name, thumbnail_image_id, unit_price, quantity, total_price, point_amount, toss_amount,
                    status, payment_status, payment_expires_at, recipient_name, phone, postal_code, address_line1,
                    created_at, updated_at)
                VALUES (1, 1, 1, 'migration-order', 'migration-toss', 1, '구매 당시 이름', 31, 1000, 1, 1000, 1000, 0,
                    'PAID', 'PAID', NOW(6), '테스트', '00000000000', '00000', '테스트 주소', NOW(6), NOW(6))
                """);
            sql.executeUpdate("""
                INSERT INTO operator_notifications (id, recipient_id, event_key, type, group_buy_id, order_id, created_at, updated_at)
                VALUES (1, 1, 'ORDER_PAID-1', 'ORDER_PAID', 1, 1, NOW(6), NOW(6))
                """);
        }
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()).target("19").load().migrate();
        try (var connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             var sql = connection.createStatement()) {
            try (var row = sql.executeQuery("SELECT * FROM orders WHERE id = 1")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getString("order_type")).isEqualTo("GROUP_BUY");
                assertThat(row.getLong("product_id")).isEqualTo(1);
                assertThat(row.getLong("group_buy_id")).isEqualTo(1);
                assertThat(row.getLong("thumbnail_image_id")).isEqualTo(31);
                assertThat(row.getString("product_name")).isEqualTo("구매 당시 이름");
                assertThat(row.getLong("total_price")).isEqualTo(1000);
            }
            try (var row = sql.executeQuery("SELECT product_id FROM operator_notifications WHERE id = 1")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getLong(1)).isEqualTo(1);
            }
            try (var row = sql.executeQuery("SELECT sale_enabled, stock_quantity FROM products WHERE id = 1")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getBoolean(1)).isFalse();
                assertThat(row.getInt(2)).isZero();
            }
            assertThatThrownBy(() -> sql.executeUpdate("UPDATE orders SET group_buy_id = NULL WHERE id = 1"))
                    .isInstanceOf(SQLException.class);
            sql.executeUpdate("UPDATE products SET stock_quantity = 5, reserved_quantity = 1 WHERE id = 1");
            sql.executeUpdate("UPDATE group_buys SET reserved_quantity = 2, paid_quantity = 1, status = 'OPEN' WHERE id = 1");
            // The two pending group units are backed by the old separate allocation.
            sql.executeUpdate("""
                INSERT INTO orders (id, member_id, group_buy_id, product_id, order_type, idempotency_key,
                    toss_order_id, address_id, product_name, unit_price, quantity, total_price, point_amount,
                    toss_amount, status, payment_status, payment_expires_at, recipient_name, phone,
                    postal_code, address_line1, created_at, updated_at)
                SELECT 2, member_id, group_buy_id, product_id, order_type, 'pending-migration',
                    'pending-toss', address_id, product_name, 1000, 2, 2000, 0, 2000,
                    'PAYMENT_PENDING', 'PENDING', payment_expires_at, recipient_name, phone,
                    postal_code, address_line1, created_at, updated_at FROM orders WHERE id = 1
                """);
            sql.executeUpdate("""
                INSERT INTO orders (id, member_id, group_buy_id, product_id, order_type, idempotency_key,
                    toss_order_id, address_id, product_name, unit_price, quantity, total_price, point_amount,
                    toss_amount, status, payment_status, payment_expires_at, recipient_name, phone,
                    postal_code, address_line1, created_at, updated_at)
                SELECT 3, member_id, NULL, product_id, 'DIRECT', 'direct-migration',
                    'direct-toss', address_id, product_name, 1000, 1, 1000, 0, 1000,
                    'PAYMENT_PENDING', 'PENDING', payment_expires_at, recipient_name, phone,
                    postal_code, address_line1, created_at, updated_at FROM orders WHERE id = 1
                """);
        }
        Flyway latest = Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()).load();
        latest.migrate();
        latest.migrate();
        try (var connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             var sql = connection.createStatement()) {
            try (var row = sql.executeQuery("SELECT stock_quantity, reserved_quantity FROM products WHERE id = 1")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getInt(1)).isEqualTo(7);
                assertThat(row.getInt(2)).isEqualTo(3);
                assertThat(row.getInt(1) - row.getInt(2)).isEqualTo(4);
            }
            try (var row = sql.executeQuery("SELECT max_quantity, reserved_quantity, paid_quantity FROM group_buys WHERE id = 1")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getInt(1)).isEqualTo(10);
                assertThat(row.getInt(2)).isEqualTo(2);
                assertThat(row.getInt(3)).isEqualTo(1);
            }
        }
    }
}
