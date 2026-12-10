package com.slotsnap.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Builds the connection pool from one {@code DATABASE_URL} when the host provides it.
 *
 * <p>Managed hosts hand out a single connection URL such as {@code
 * postgres://user:password@host:5432/database}. The JDBC driver needs the same URL with an {@code
 * jdbc:} prefix, so the prefix is added here. When {@code DATABASE_URL} is not set, Spring Boot
 * builds the pool from {@code DB_URL}, {@code DB_USER} and {@code DB_PASSWORD} as before.
 */
@Configuration
@ConditionalOnExpression("!'${DATABASE_URL:}'.isEmpty()")
public class DatabaseConfig {

  private static final String POSTGRES_SCHEME = "postgres://";
  private static final String POSTGRESQL_SCHEME = "postgresql://";

  @Bean
  HikariDataSource dataSource(Environment environment) {
    HikariDataSource dataSource = new HikariDataSource();
    dataSource.setPoolName("slotsnap");
    dataSource.setJdbcUrl(toJdbcUrl(environment.getProperty("DATABASE_URL")));
    dataSource.setMaximumPoolSize(environment.getProperty("DB_POOL_SIZE", Integer.class, 10));
    dataSource.setMinimumIdle(2);
    return dataSource;
  }

  /**
   * Turns a host-provided connection URL into a JDBC URL.
   *
   * @throws IllegalArgumentException when the scheme is neither {@code postgres://} nor {@code
   *     postgresql://} and the URL is not already a JDBC URL
   */
  static String toJdbcUrl(String databaseUrl) {
    if (databaseUrl == null || databaseUrl.isBlank()) {
      throw new IllegalArgumentException("DATABASE_URL is empty");
    }
    if (databaseUrl.startsWith("jdbc:")) {
      return databaseUrl;
    }
    if (databaseUrl.startsWith(POSTGRES_SCHEME)) {
      return "jdbc:postgresql://" + databaseUrl.substring(POSTGRES_SCHEME.length());
    }
    if (databaseUrl.startsWith(POSTGRESQL_SCHEME)) {
      return "jdbc:postgresql://" + databaseUrl.substring(POSTGRESQL_SCHEME.length());
    }
    throw new IllegalArgumentException(
        "DATABASE_URL must start with postgres://, postgresql:// or jdbc:postgresql://");
  }
}
