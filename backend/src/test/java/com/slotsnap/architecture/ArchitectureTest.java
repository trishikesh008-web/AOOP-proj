package com.slotsnap.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Enforces the bounded-context architecture: a context only talks to another context through its
 * {@code api} package, domain packages stay free of framework code, and web layers never call other
 * contexts' persistence directly.
 */
@AnalyzeClasses(packages = "com.slotsnap")
class ArchitectureTest {

  @ArchTest
  static final ArchRule domain_is_framework_free =
      noClasses()
          .that()
          .resideInAPackage("..domain..")
          // EventEnvelope is the shared event carrier and holds JSON payloads by design.
          .and()
          .doNotHaveSimpleName("EventEnvelope")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "org.springframework..",
              "jakarta.persistence..",
              "org.hibernate..",
              "com.fasterxml..");

  @ArchTest
  static final ArchRule booking_only_uses_other_context_apis =
      noClasses()
          .that()
          .resideInAPackage("com.slotsnap.booking..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "com.slotsnap.payments.app..",
              "com.slotsnap.payments.infra..",
              "com.slotsnap.payments.domain..",
              "com.slotsnap.payments.web..",
              "com.slotsnap.membership.app..",
              "com.slotsnap.membership.infra..",
              "com.slotsnap.membership.domain..",
              "com.slotsnap.membership.web..",
              "com.slotsnap.facility.app..",
              "com.slotsnap.facility.infra..",
              "com.slotsnap.facility.domain..",
              "com.slotsnap.facility.web..");

  @ArchTest
  static final ArchRule payments_only_uses_other_context_apis =
      noClasses()
          .that()
          .resideInAPackage("com.slotsnap.payments..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "com.slotsnap.booking.app..",
              "com.slotsnap.booking.infra..",
              "com.slotsnap.booking.domain..",
              "com.slotsnap.booking.web..",
              "com.slotsnap.membership.app..",
              "com.slotsnap.membership.infra..",
              "com.slotsnap.membership.domain..",
              "com.slotsnap.membership.web..",
              "com.slotsnap.facility.app..",
              "com.slotsnap.facility.infra..",
              "com.slotsnap.facility.domain..",
              "com.slotsnap.facility.web..");

  @ArchTest
  static final ArchRule membership_only_uses_other_context_apis =
      noClasses()
          .that()
          .resideInAPackage("com.slotsnap.membership..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "com.slotsnap.booking.app..",
              "com.slotsnap.booking.infra..",
              "com.slotsnap.booking.domain..",
              "com.slotsnap.booking.web..",
              "com.slotsnap.payments.app..",
              "com.slotsnap.payments.infra..",
              "com.slotsnap.payments.domain..",
              "com.slotsnap.payments.web..",
              "com.slotsnap.facility.app..",
              "com.slotsnap.facility.infra..",
              "com.slotsnap.facility.domain..",
              "com.slotsnap.facility.web..");

  @ArchTest
  static final ArchRule facility_only_uses_other_context_apis =
      noClasses()
          .that()
          .resideInAPackage("com.slotsnap.facility..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "com.slotsnap.booking.app..",
              "com.slotsnap.booking.infra..",
              "com.slotsnap.booking.domain..",
              "com.slotsnap.booking.web..",
              "com.slotsnap.payments.app..",
              "com.slotsnap.payments.infra..",
              "com.slotsnap.payments.domain..",
              "com.slotsnap.payments.web..",
              "com.slotsnap.membership.app..",
              "com.slotsnap.membership.infra..",
              "com.slotsnap.membership.domain..",
              "com.slotsnap.membership.web..");

  @ArchTest
  static final ArchRule controllers_do_not_use_repositories =
      noClasses()
          .that()
          .resideInAPackage("..web..")
          .should()
          .dependOnClassesThat()
          .haveSimpleNameEndingWith("Repository");
}
