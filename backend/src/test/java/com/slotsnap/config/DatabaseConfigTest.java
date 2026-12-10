package com.slotsnap.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class DatabaseConfigTest {

  @Test
  void turnsHostPostgresUrlIntoJdbcUrl() {
    assertThat(DatabaseConfig.toJdbcUrl("postgres://slotsnap:pw@db:5432/slotsnap"))
        .isEqualTo("jdbc:postgresql://slotsnap:pw@db:5432/slotsnap");
  }

  @Test
  void acceptsPostgresqlScheme() {
    assertThat(DatabaseConfig.toJdbcUrl("postgresql://slotsnap:pw@db/slotsnap"))
        .isEqualTo("jdbc:postgresql://slotsnap:pw@db/slotsnap");
  }

  @Test
  void keepsAnExistingJdbcUrl() {
    assertThat(DatabaseConfig.toJdbcUrl("jdbc:postgresql://127.0.0.1:5540/slotsnap"))
        .isEqualTo("jdbc:postgresql://127.0.0.1:5540/slotsnap");
  }

  @Test
  void rejectsAnUnknownSchemeAndAnEmptyValue() {
    assertThatIllegalArgumentException().isThrownBy(() -> DatabaseConfig.toJdbcUrl("mysql://db/x"));
    assertThatIllegalArgumentException().isThrownBy(() -> DatabaseConfig.toJdbcUrl(" "));
  }
}
