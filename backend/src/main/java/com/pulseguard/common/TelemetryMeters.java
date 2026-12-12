package com.pulseguard.common;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class TelemetryMeters {

    private static final Set<String> ALLOWED_TAG_KEYS = Set.of(
            "outcome",
            "severity",
            "channel_type",
            "delivery_status"
    );

    private final MeterRegistry registry;
    private final AtomicLong schedulerLagMillis = new AtomicLong(0L);

    public TelemetryMeters(MeterRegistry registry) {
        this.registry = registry;
        Gauge.builder("pulseguard.scheduler.lag.seconds", schedulerLagMillis, ms -> ms.get() / 1000.0)
                .description("Lag between due monitor next_check_at and probe execution")
                .register(registry);
    }

    public void assertAllowedTags(Map<String, String> tags) {
        if (tags == null) {
            throw new IllegalArgumentException("Metric tags map must not be null");
        }
        for (Map.Entry<String, String> entry : tags.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (!ALLOWED_TAG_KEYS.contains(key)) {
                throw new IllegalArgumentException(
                        "High-cardinality or unapproved metric tag key forbidden: " + key);
            }
            if (value == null || value.isBlank() || value.length() > 64) {
                throw new IllegalArgumentException(
                        "Invalid metric tag value for key: " + key);
            }
        }
    }

    public void recordCheck(String outcome, Duration latency) {
        assertAllowedTags(Map.of("outcome", outcome));
        Counter.builder("pulseguard.checks.total")
                .tag("outcome", outcome)
                .register(registry)
                .increment();
        Timer.builder("pulseguard.checks.latency")
                .tag("outcome", outcome)
                .publishPercentileHistogram(false)
                .register(registry)
                .record(latency);
    }

    public void recordDrift(String severity) {
        assertAllowedTags(Map.of("severity", severity));
        Counter.builder("pulseguard.drift.total")
                .tag("severity", severity)
                .register(registry)
                .increment();
    }

    public void recordAlert(String channelType, String deliveryStatus) {
        assertAllowedTags(Map.of("channel_type", channelType, "delivery_status", deliveryStatus));
        Counter.builder("pulseguard.alerts.total")
                .tag("channel_type", channelType)
                .tag("delivery_status", deliveryStatus)
                .register(registry)
                .increment();
    }

    public void recordSchedulerLag(double lagSeconds) {
        long clampedMs = Math.max(0L, Math.round(lagSeconds * 1000.0));
        schedulerLagMillis.set(clampedMs);
    }
}
