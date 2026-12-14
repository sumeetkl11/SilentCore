package com.pulseguard.alert;

import com.pulseguard.alert.AlertDtos.AlertPayload;
import com.pulseguard.drift.SchemaDriftClassifier;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EmailTemplateRendererTest {

    private final EmailTemplateRenderer renderer = new EmailTemplateRenderer();

    @Test
    void scriptInMonitorNameIsEscaped() {
        AlertPayload alert = new AlertPayload(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "<script>alert(1)</script>", "CONFIRMED_DOWN", "CRITICAL",
                "Service down", Instant.now(),
                null, null, null, null, null
        );

        String html = renderer.renderHtml(alert);

        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;");
        assertThat(html).doesNotContain("<script>alert(1)</script>");
    }

    @Test
    void scriptInSummaryIsEscaped() {
        AlertPayload alert = new AlertPayload(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Billing API", "CONFIRMED_DOWN", "CRITICAL",
                "<script>steal()</script>", Instant.now(),
                null, null, null, null, null
        );

        String html = renderer.renderHtml(alert);

        assertThat(html).contains("&lt;script&gt;steal()&lt;/script&gt;");
        assertThat(html).doesNotContain("<script>steal()</script>");
    }

    @Test
    void schemaDriftRendersJsonPathRows() {
        List<SchemaDriftClassifier.StructuralDiffItem> changes = List.of(
                new SchemaDriftClassifier.StructuralDiffItem("$.data.tracking_id", "REQUIRED_FIELD_REMOVED", "STRING", "MISSING", SchemaDriftClassifier.DriftSeverity.BREAKING),
                new SchemaDriftClassifier.StructuralDiffItem("$.data.user.id", "TYPE_CHANGED", "INTEGER", "STRING", SchemaDriftClassifier.DriftSeverity.BREAKING),
                new SchemaDriftClassifier.StructuralDiffItem("$.meta.new_field", "NEW_OPTIONAL_FIELD", "MISSING", "BOOLEAN", SchemaDriftClassifier.DriftSeverity.INFO)
        );

        AlertPayload alert = new AlertPayload(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Billing API", "SCHEMA_DRIFT", "BREAKING",
                "BREAKING schema drift detected (3 change(s))", Instant.now(),
                null, null, null, changes, null
        );

        String html = renderer.renderHtml(alert);

        // Should render drift table rows with JSON paths
        assertThat(html).contains("$.data.tracking_id");
        assertThat(html).contains("REQUIRED_FIELD_REMOVED");
        assertThat(html).contains("$.data.user.id");
        assertThat(html).contains("TYPE_CHANGED");
        assertThat(html).contains("$.meta.new_field");
        assertThat(html).contains("NEW_OPTIONAL_FIELD");
    }

    @Test
    void breakingSeverityRendersRedBadgeAndCta() {
        AlertPayload alert = new AlertPayload(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Payment API", "CONFIRMED_DOWN", "BREAKING",
                "Payment processing failed", Instant.now(),
                "https://api.example.com/pay", 500, 1250, null,
                "https://app.pulseguard.dev/incidents/123"
        );

        String html = renderer.renderHtml(alert);

        // BREAKING should have red badge
        assertThat(html).contains("background:#dc2626"); // red-600
        assertThat(html).contains("BREAKING");
        // Should have CTA link
        assertThat(html).contains("href=\"https://app.pulseguard.dev/incidents/123\"");
        assertThat(html).contains("View Incident");
    }

    @Test
    void criticalSeverityRendersOrangeBadgeAndCta() {
        AlertPayload alert = new AlertPayload(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Auth Service", "CONFIRMED_DOWN", "CRITICAL",
                "Authentication down", Instant.now(),
                "https://api.example.com/auth", 503, 800, null,
                "https://app.pulseguard.dev/incidents/456"
        );

        String html = renderer.renderHtml(alert);

        // CRITICAL should have orange badge
        assertThat(html).contains("background:#ea580c"); // orange-600
        assertThat(html).contains("CRITICAL");
        assertThat(html).contains("href=\"https://app.pulseguard.dev/incidents/456\"");
    }

    @Test
    void infoSeverityRendersBlueBadgeAndCta() {
        AlertPayload alert = new AlertPayload(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Analytics API", "RECOVERED", "INFO",
                "Service recovered", Instant.now(),
                "https://api.example.com/analytics", 200, 150, null,
                "https://app.pulseguard.dev/incidents/789"
        );

        String html = renderer.renderHtml(alert);

        // INFO should have blue badge
        assertThat(html).contains("background:#2563eb"); // blue-600
        assertThat(html).contains("INFO");
        assertThat(html).contains("href=\"https://app.pulseguard.dev/incidents/789\"");
    }

    @Test
    void warningSeverityRendersAmberBadge() {
        AlertPayload alert = new AlertPayload(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "API Gateway", "DEGRADED", "WARNING",
                "High latency detected", Instant.now(),
                "https://api.example.com/gateway", 200, 2500, null,
                "https://app.pulseguard.dev/incidents/999"
        );

        String html = renderer.renderHtml(alert);

        // WARNING should have amber badge
        assertThat(html).contains("background:#d97706"); // amber-600
        assertThat(html).contains("WARNING");
    }

    @Test
    void rendersTargetUrlAndStatusCodeAndLatency() {
        AlertPayload alert = new AlertPayload(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Billing API", "CONFIRMED_DOWN", "CRITICAL",
                "3 consecutive failures", Instant.now(),
                "https://api.example.com/health", 500, 1250, null,
                "https://app.pulseguard.dev/incidents/123"
        );

        String html = renderer.renderHtml(alert);

        assertThat(html).contains("https://api.example.com/health");
        assertThat(html).contains("500");
        assertThat(html).contains("1250ms");
    }

    @Test
    void rendersGmailSafeInlineCss() {
        AlertPayload alert = new AlertPayload(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Test Monitor", "CONFIRMED_DOWN", "CRITICAL",
                "Test summary", Instant.now(),
                null, null, null, null, null
        );

        String html = renderer.renderHtml(alert);

        // Should be a complete HTML document with inline CSS (Gmail-safe)
        assertThat(html).contains("<!DOCTYPE html>");
        assertThat(html).contains("<html");
        assertThat(html).contains("<head>");
        assertThat(html).contains("<style>");
        assertThat(html).contains("</style>");
        assertThat(html).contains("<body");
        assertThat(html).contains("</body>");
        assertThat(html).contains("</html>");

        // Should not contain external CSS references
        assertThat(html).doesNotContain("<link rel=\"stylesheet\"");
        assertThat(html).doesNotContain("stylesheet");
    }

    @Test
    void includesUnsubscribeLinkInFooter() {
        AlertPayload alert = new AlertPayload(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Test Monitor", "CONFIRMED_DOWN", "CRITICAL",
                "Test summary", Instant.now(),
                null, null, null, null, null
        );

        String html = renderer.renderHtml(alert, "https://app.pulseguard.dev/settings/alerts");

        assertThat(html).contains("href=\"https://app.pulseguard.dev/settings/alerts\"");
        assertThat(html).contains("Manage alerts");
        assertThat(html).contains("Unsubscribe");
    }
}