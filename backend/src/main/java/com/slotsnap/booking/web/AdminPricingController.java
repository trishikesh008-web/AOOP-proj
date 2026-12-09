package com.slotsnap.booking.web;

import com.slotsnap.booking.app.PricingService;
import com.slotsnap.booking.domain.pricing.PricingKind;
import com.slotsnap.booking.infra.PricingRuleEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin editing of peak/off-peak/weekend pricing rules. */
@RestController
@RequestMapping("/api/admin/pricing-rules")
public class AdminPricingController {

  private final PricingService pricing;

  public AdminPricingController(PricingService pricing) {
    this.pricing = pricing;
  }

  @GetMapping
  public List<Map<String, Object>> list() {
    return pricing.rules().stream().map(AdminPricingController::view).toList();
  }

  @GetMapping("/kinds")
  public List<String> kinds() {
    return Arrays.stream(PricingKind.values()).map(Enum::name).toList();
  }

  @PostMapping
  public Map<String, Object> create(@Valid @RequestBody RuleRequest request) {
    return view(
        pricing.createRule(
            request.name(),
            PricingKind.valueOf(request.kind()),
            days(request.daysOfWeek()),
            parseTime(request.startTime()),
            parseTime(request.endTime()),
            request.multiplier(),
            request.priority(),
            request.active()));
  }

  @PutMapping("/{id}")
  public Map<String, Object> update(
      @PathVariable UUID id, @Valid @RequestBody RuleRequest request) {
    return view(
        pricing.updateRule(
            id,
            request.name(),
            PricingKind.valueOf(request.kind()),
            days(request.daysOfWeek()),
            parseTime(request.startTime()),
            parseTime(request.endTime()),
            request.multiplier(),
            request.priority(),
            request.active()));
  }

  @DeleteMapping("/{id}")
  public void delete(@PathVariable UUID id) {
    pricing.deleteRule(id);
  }

  private static Set<DayOfWeek> days(List<Integer> values) {
    return values.stream().map(DayOfWeek::of).collect(Collectors.toSet());
  }

  private static LocalTime parseTime(String value) {
    return value == null || value.isBlank() ? null : LocalTime.parse(value);
  }

  private static Map<String, Object> view(PricingRuleEntity entity) {
    Map<String, Object> map = new java.util.LinkedHashMap<>();
    map.put("id", entity.getId());
    map.put("name", entity.getName());
    map.put("kind", entity.getKind().name());
    map.put("daysOfWeek", Arrays.asList(entity.getDaysOfWeek()));
    map.put("startTime", entity.getStartTime() == null ? null : entity.getStartTime().toString());
    map.put("endTime", entity.getEndTime() == null ? null : entity.getEndTime().toString());
    map.put("multiplier", entity.getMultiplier());
    map.put("priority", entity.getPriority());
    map.put("active", entity.isActive());
    return map;
  }

  /** Pricing rule payload. */
  public record RuleRequest(
      @NotBlank String name,
      @NotBlank String kind,
      @NotEmpty List<Integer> daysOfWeek,
      String startTime,
      String endTime,
      @NotNull @DecimalMin("0.01") BigDecimal multiplier,
      @Min(0) int priority,
      boolean active) {}
}
