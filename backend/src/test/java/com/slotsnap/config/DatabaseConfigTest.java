package com.slotsnap.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.slotsnap.config.DatabaseConfig.ConnectionUrl;
import org.junit.jupiter.api.Test;

class DatabaseConfigTest {

  @Test
  void splitsCredentialsOutOfTheHostUrl() {
    ConnectionUrl url = ConnectionUrl.parse("postgres://slotsnap:pw@db:5432/slotsnap");

    assertThat(url.jdbcUrl()).isEqualTo("jdbc:postgresql://db:5432/slotsnap");
    assertThat(url.username()).isEqualTo("slotsnap");
    assertThat(url.password()).isEqualTo("pw");
  }

  @Test
  void keepsQueryParametersAndDecodesThePassword() {
    ConnectionUrl url =
        ConnectionUrl.parse(
            "postgres://owner:p%40ss@ep-pooler.neon.tech/neondb?sslmode=require&channel_binding=require");

    assertThat(url.jdbcUrl())
        .isEqualTo(
            "jdbc:postgresql://ep-pooler.neon.tech/neondb?sslmode=require&channel_binding=require");
    assertThat(url.username()).isEqualTo("owner");
    assertThat(url.password()).isEqualTo("p@ss");
  }

  @Test
  void acceptsThePostgresqlSchemeWithoutCredentials() {
    ConnectionUrl url = ConnectionUrl.parse("postgresql://db.local/slotsnap");

    assertThat(url.jdbcUrl()).isEqualTo("jdbc:postgresql://db.local/slotsnap");
    assertThat(url.username()).isNull();
    assertThat(url.password()).isNull();
  }

  @Test
  void keepsAnExistingJdbcUrl() {
    ConnectionUrl url = ConnectionUrl.parse("jdbc:postgresql://u:p@127.0.0.1:5540/slotsnap");

    assertThat(url.jdbcUrl()).isEqualTo("jdbc:postgresql://127.0.0.1:5540/slotsnap");
    assertThat(url.username()).isEqualTo("u");
    assertThat(url.password()).isEqualTo("p");
  }

  @Test
  void rejectsAnUnknownSchemeAndAnEmptyValue() {
    assertThatIllegalArgumentException().isThrownBy(() -> ConnectionUrl.parse("mysql://db/x"));
    assertThatIllegalArgumentException().isThrownBy(() -> ConnectionUrl.parse(" "));
  }
}
