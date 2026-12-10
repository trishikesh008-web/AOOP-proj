package com.slotsnap.config;

import com.zaxxer.hikari.HikariDataSource;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Builds the connection pool from one {@code DATABASE_URL} when the host provides it.
 *
 * <p>Managed hosts hand out a single URL such as {@code
 * postgres://user:password@host:5432/database?sslmode=require}. The JDBC driver needs the {@code
 * jdbc:} prefix and separate credentials, because it reads {@code user:password@} as part of the
 * host name. This class splits the URL into both parts.
 *
 * <p>When {@code DATABASE_URL} is not set, Spring Boot builds the pool from {@code DB_URL}, {@code
 * DB_USER} and {@code DB_PASSWORD} as before.
 */
@Configuration
@ConditionalOnExpression("!'${DATABASE_URL:}'.isEmpty()")
public class DatabaseConfig {

  private static final String POSTGRES_SCHEME = "postgres://";
  private static final String POSTGRESQL_SCHEME = "postgresql://";
  private static final String JDBC_PREFIX = "jdbc:";

  @Bean
  HikariDataSource dataSource(Environment environment) {
    ConnectionUrl url = ConnectionUrl.parse(environment.getProperty("DATABASE_URL"));
    HikariDataSource dataSource = new HikariDataSource();
    dataSource.setPoolName("slotsnap");
    dataSource.setDriverClassName("org.postgresql.Driver");
    dataSource.setJdbcUrl(url.jdbcUrl());
    if (url.username() != null) {
      dataSource.setUsername(url.username());
    }
    if (url.password() != null) {
      dataSource.setPassword(url.password());
    }
    dataSource.setMaximumPoolSize(environment.getProperty("DB_POOL_SIZE", Integer.class, 10));
    dataSource.setMinimumIdle(2);
    return dataSource;
  }

  /** A JDBC URL with the credentials taken out of it. */
  record ConnectionUrl(String jdbcUrl, String username, String password) {

    /**
     * Splits a host connection URL into a JDBC URL and credentials.
     *
     * @throws IllegalArgumentException when the scheme is not postgres, postgresql or JDBC
     */
    static ConnectionUrl parse(String databaseUrl) {
      if (databaseUrl == null || databaseUrl.isBlank()) {
        throw new IllegalArgumentException("DATABASE_URL is empty");
      }
      String url = databaseUrl.strip();
      if (url.startsWith(JDBC_PREFIX)) {
        url = url.substring(JDBC_PREFIX.length());
      }
      if (url.startsWith(POSTGRES_SCHEME)) {
        url = POSTGRESQL_SCHEME + url.substring(POSTGRES_SCHEME.length());
      }
      if (!url.startsWith(POSTGRESQL_SCHEME)) {
        throw new IllegalArgumentException(
            "DATABASE_URL must start with postgres://, postgresql:// or jdbc:postgresql://");
      }

      String userInfo = null;
      int hostStart = POSTGRESQL_SCHEME.length();
      int at = url.indexOf('@', hostStart);
      if (at > hostStart) {
        userInfo = url.substring(hostStart, at);
        url = url.substring(0, hostStart) + url.substring(at + 1);
      }

      String username = null;
      String password = null;
      if (userInfo != null && !userInfo.isEmpty()) {
        int colon = userInfo.indexOf(':');
        username = decode(colon < 0 ? userInfo : userInfo.substring(0, colon));
        password = colon < 0 ? null : decode(userInfo.substring(colon + 1));
      }
      return new ConnectionUrl(JDBC_PREFIX + url, username, password);
    }

    /** Percent-decodes one URL part, because hosts encode characters such as `@` in passwords. */
    private static String decode(String value) {
      return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
  }
}
