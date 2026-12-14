package com.github.posclean.infrastructure;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;

import java.sql.Connection;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The application starts on PostgreSQL, with its schema under Flyway's control.
 */
@SpringBootTest
class PersistenceSetupIT extends AbstractPostgresIT {

    @Autowired
    DataSource dataSource;

    @Autowired
    Flyway flyway;

    @Test
    void datasourceIsPostgres() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getDatabaseProductName()).isEqualTo("PostgreSQL");
        }
    }

    @Test
    void flywayHasMigratedTheSchemaAtStartup() {
        assertThat(flyway.info().pending()).isEmpty();
    }

}
