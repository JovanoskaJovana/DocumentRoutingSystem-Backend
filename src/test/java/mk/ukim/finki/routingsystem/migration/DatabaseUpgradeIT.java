package mk.ukim.finki.routingsystem.migration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A database from November: it has the tables of V1 and a customer's data, but it has never seen Flyway.
 */
@Testcontainers
class DatabaseUpgradeIT {

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  @BeforeEach
  void createNovemberDatabase() throws SQLException {
    execute("drop schema public cascade");
    execute("create schema public");
    flyway().target("1").load().migrate();
    execute("drop table flyway_schema_history");
    execute("insert into company (name, code, active) values ('Old customer', 'OLD', true)");
  }

  @Test
  void withABaselineOnlyTheNewMigrationsRunAndTheDataStays() throws SQLException {
    Flyway flyway = flyway().baselineOnMigrate(true).baselineVersion("1").load();

    flyway.migrate();

    assertThat(flyway.info().pending()).isEmpty();
    assertThat(count("company")).isEqualTo(1);
    assertThat(count("outbox_event")).isZero();
    assertThat(count("notification")).isZero();
  }

  @Test
  void withoutABaselineFlywayRefusesToTouchADatabaseItDoesNotKnow() {
    assertThatThrownBy(() -> flyway().load().migrate()).isInstanceOf(FlywayException.class);
  }

  private static FluentConfiguration flyway() {
    return Flyway.configure()
            .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
            .locations("classpath:db/migration");
  }

  private static void execute(String sql) throws SQLException {
    try (Connection connection = connect(); Statement statement = connection.createStatement()) {
      statement.execute(sql);
    }
  }

  private static int count(String table) throws SQLException {
    try (Connection connection = connect(); Statement statement = connection.createStatement();
         ResultSet result = statement.executeQuery("select count(*) from " + table)) {
      result.next();
      return result.getInt(1);
    }
  }

  private static Connection connect() throws SQLException {
    return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
  }
}
