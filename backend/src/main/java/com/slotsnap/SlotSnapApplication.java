package com.slotsnap;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * SlotSnap application entry point.
 *
 * <p>Runs all four bounded contexts (facility, booking, membership, payments) plus the shared
 * notification/identity infrastructure in a single Spring Boot process.
 */
@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class SlotSnapApplication {

  public static void main(String[] args) {
    SpringApplication.run(SlotSnapApplication.class, args);
  }
}
