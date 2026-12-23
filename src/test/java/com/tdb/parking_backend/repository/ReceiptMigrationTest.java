package com.tdb.parking_backend.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

class ReceiptMigrationTest {
    @Test
    void upgradeSeedsExistingSequencesIncludingCancelledReceipts() {
        var datasource =
                new DriverManagerDataSource(
                        "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
                        "sa",
                        "");
        try {
            var schema = new ResourceDatabasePopulator();
            for (String version : new String[] {"1.0.0", "1.2.0", "1.3.0", "1.4.0"}) {
                schema.addScript(
                        new ClassPathResource("db/changelog/changelog-" + version + ".sql"));
            }
            schema.execute(datasource);
            var jdbc = new JdbcTemplate(datasource);
            jdbc.update(
                    """
                    INSERT INTO parking_windows (id, ground_code, parking_date, start_time, capacity, remaining_spaces)
                    VALUES (1, 'NLK', DATE '2027-03-31', TIME '12:00:00', 50, 50),
                           (2, 'PMP', DATE '2027-03-31', TIME '12:00:00', 50, 50)
                    """);
            jdbc.update(
                    """
                    INSERT INTO bookings (parking_window_id, pilgrim_name, phone_number, number_of_spaces,
                                          receipt_year, receipt_sequence, receipt_number, status, cancelled_at)
                    VALUES (1, 'Arun', '0123456789', 1, 2026, 312, 'NLK/2026-27/000312', 'CONFIRMED', NULL),
                           (1, 'Arun', '0123456789', 1, 2026, 313, 'NLK/2026-27/000313', 'CANCELLED', CURRENT_TIMESTAMP),
                           (1, 'Arun', '0123456789', 1, 2027, 1, 'NLK/2027-28/000001', 'CONFIRMED', NULL),
                           (2, 'Arun', '0123456789', 1, 2026, 8, 'PMP/2026-27/000008', 'CONFIRMED', NULL)
                    """);
            var before =
                    jdbc.queryForList(
                            "SELECT receipt_number FROM bookings ORDER BY id", String.class);
            new ResourceDatabasePopulator(new ClassPathResource("db/changelog/changelog-1.5.0.sql"))
                    .execute(datasource);
            assertThat(
                            jdbc.queryForList(
                                    "SELECT last_sequence FROM receipt_sequences ORDER BY ground_code, receipt_year",
                                    Long.class))
                    .containsExactly(313L, 1L, 8L);
            assertThat(
                            jdbc.queryForList(
                                    "SELECT receipt_number FROM bookings ORDER BY id",
                                    String.class))
                    .isEqualTo(before);
        } finally {
            new JdbcTemplate(datasource).execute("SHUTDOWN");
        }
    }
}
