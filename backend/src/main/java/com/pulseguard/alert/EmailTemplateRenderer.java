package com.pulseguard.alert;

import com.pulseguard.alert.AlertDtos.AlertPayload;
import com.pulseguard.drift.SchemaDriftClassifier;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class EmailTemplateRenderer {

    public String renderHtml(AlertPayload alert) {
        return renderHtml(alert, null);
    }

    public String renderHtml(AlertPayload alert, String manageAlertsUrl) {
        String monitorName = esc(alert.monitorName());
        String kind = esc(alert.kind());
        String severity = esc(alert.severity());
        String summary = esc(alert.summary());
        String occurredAt = esc(alert.occurredAt().toString());

        String severityBadge = badge(severity);
        String metaHtml = meta(alert);
        String driftHtml = drift(alert.driftLines());
        String ctaHtml = cta(alert.incidentUrl());
        String unsubscribeHtml = unsubscribe(manageAlertsUrl);

        return doctype() + htmlStart() + head() + style() + css() + headEnd() +
                bodyStart() + wrapperStart() + cardStart() +
                header(monitorName, severityBadge) +
                content(monitorName, kind, summary, metaHtml, driftHtml, ctaHtml) +
                footer(occurredAt, unsubscribeHtml) +
                cardEnd() + wrapperEnd() + bodyEnd() + htmlEnd();
    }

    private String badge(String severity) {
        String color = switch (severity.toUpperCase()) {
            case "BREAKING" -> "#dc2626";
            case "CRITICAL" -> "#ea580c";
            case "WARNING" -> "#d97706";
            case "INFO" -> "#2563eb";
            default -> "#6b7280";
        };
        return "<span class=\"badge\" style=\"background:" + color + ";\">" + esc(severity.toUpperCase()) + "</span>";
    }

    private String meta(AlertPayload alert) {
        StringBuilder sb = new StringBuilder("<table class=\"meta-table\" role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" width=\"100%\">");
        if (alert.targetUrl() != null && !alert.targetUrl().isBlank()) {
            sb.append("<tr><td class=\"meta-label\">Target URL:</td><td class=\"meta-value\"><a href=\"")
                    .append(esc(alert.targetUrl())).append("\">").append(esc(alert.targetUrl())).append("</a></td></tr>");
        }
        if (alert.statusCode() != null) {
            sb.append("<tr><td class=\"meta-label\">Status Code:</td><td class=\"meta-value\">")
                    .append(esc(String.valueOf(alert.statusCode()))).append("</td></tr>");
        }
        if (alert.latencyMs() != null) {
            sb.append("<tr><td class=\"meta-label\">Latency:</td><td class=\"meta-value\">")
                    .append(esc(alert.latencyMs() + "ms")).append("</td></tr>");
        }
        return sb.append("</table>").toString();
    }

    private String drift(List<SchemaDriftClassifier.StructuralDiffItem> items) {
        if (items == null || items.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(
                "<h3 class=\"drift-title\">Schema Drift Details</h3>" +
                "<table class=\"drift-table\" role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" width=\"100%\">" +
                "<thead><tr><th class=\"drift-th\">JSON Path</th><th class=\"drift-th\">Change Type</th>" +
                "<th class=\"drift-th\">Expected</th><th class=\"drift-th\">Actual</th><th class=\"drift-th\">Severity</th></tr></thead><tbody>");
        for (SchemaDriftClassifier.StructuralDiffItem item : items) {
            String color = switch (item.severity()) {
                case BREAKING -> "#dc2626";
                case WARNING -> "#d97706";
                case INFO -> "#2563eb";
                default -> "#6b7280";
            };
            sb.append("<tr><td class=\"drift-td\"><code>").append(esc(item.path())).append("</code></td>")
                    .append("<td class=\"drift-td\">").append(esc(item.changeType())).append("</td>")
                    .append("<td class=\"drift-td\">").append(esc(item.expectedType())).append("</td>")
                    .append("<td class=\"drift-td\">").append(esc(item.actualType())).append("</td>")
                    .append("<td class=\"drift-td\"><span class=\"drift-severity\" style=\"background:\")
                    .append(color).append(";\">").append(esc(item.severity().name())).append("</span></td></tr>");
        }
        return sb.append("</tbody></table>").toString();
    }

    private String cta(String url) {
        return (url == null || url.isBlank()) ? "" :
                "<p class=\"cta-wrapper\"><a class=\"cta-button\" href=\"" + esc(url) + "\">View Incident</a></p>";
    }

    private String unsubscribe(String url) {
        if (url == null || url.isBlank()) {
            return "<p class=\"unsubscribe\">You received this alert because you have monitoring configured in SilentCore.</p>";
        }
        return "<p class=\"unsubscribe\">You received this alert because you have monitoring configured in SilentCore. " +
                "<a href=\"" + esc(url) + "\">Manage alerts</a> | <a href=\"" + esc(url) + "\">Unsubscribe</a></p>";
    }

    private String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private String doctype() { return "<!DOCTYPE html>"; }
    private String htmlStart() { return "<html>"; }
    private String head() { return "<head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"; }
    private String style() { return "<style>"; }
    private String headEnd() { return "</style></head>"; }
    private String bodyStart() { return "<body>"; }
    private String wrapperStart() { return "<table role=\"presentation\" class=\"wrapper\" cellpadding=\"0\" cellspacing=\"0\" width=\"100%\"><tr><td align=\"center\">"; }
    private String cardStart() { return "<table role=\"presentation\" class=\"card\" cellpadding=\"0\" cellspacing=\"0\" width=\"600\">"; }
    private String header(String monitorName, String badge) { return "<tr><td class=\"header\"><span class=\"logo\">SilentCore</span>" + badge + "</td></tr>"; }
    private String content(String monitorName, String kind, String summary, String meta, String drift, String cta) {
        return "<tr><td class=\"content\"><h1 class=\"monitor-name\">" + monitorName + "</h1>" +
                "<p class=\"kind\">" + kind + "</p><p class=\"summary\">" + summary + "</p>" + meta + drift + cta + "</td></tr>";
    }
    private String footer(String occurredAt, String unsubscribe) { return "<tr><td class=\"footer\"><p class=\"timestamp\">Occurred at: " + occurredAt + "</p>" + unsubscribe + "</td></tr>"; }
    private String cardEnd() { return "</table>"; }
    private String wrapperEnd() { return "</td></tr></table>"; }
    private String bodyEnd() { return "</body>"; }
    private String htmlEnd() { return "</html>"; }

    private String css() {
        return "body{margin:0;padding:24px 12px;background:#f3f4f6;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;line-height:1.5;-webkit-text-size-adjust:100%;}.wrapper{width:100%;max-width:600px;}.card{background:#fff;border-radius:12px;overflow:hidden;box-shadow:0 1px 3px rgba(0,0,0,.1);}.header{padding:24px 24px 16px;background:#111827;text-align:center;}.logo{font-size:20px;font-weight:700;color:#fff;letter-spacing:-.02em;}.badge{display:inline-block;padding:4px 12px;border-radius:9999px;font-size:11px;font-weight:600;color:#fff;text-transform:uppercase;letter-spacing:.05em;margin-top:8px;}.content{padding:24px;}.monitor-name{margin:0 0 8px;font-size:22px;font-weight:700;color:#111827;line-height:1.3;}.kind{margin:0 0 12px;font-size:14px;color:#6b7280;text-transform:uppercase;letter-spacing:.05em;}.summary{margin:0 0 16px;font-size:15px;color:#374151;}.meta-table{margin:16px 0;font-size:14px;color:#374151;border-collapse:collapse;}.meta-label{padding:6px 12px 6px 0;font-weight:600;color:#6b7280;white-space:nowrap;}.meta-value{padding:6px 0;color:#111827;word-break:break-all;}.meta-value a{color:#2563eb;text-decoration:none;}.meta-value a:hover{text-decoration:underline;}.drift-title{margin:24px 0 12px;font-size:16px;font-weight:600;color:#111827;}.drift-table{font-size:13px;color:#374151;border-collapse:collapse;width:100%;}.drift-th,.drift-td{padding:8px 12px;border-bottom:1px solid #e5e7eb;text-align:left;}.drift-th{background:#f9fafb;font-weight:600;color:#374151;}.drift-td code{background:#f3f4f6;padding:2px 6px;border-radius:4px;font-family:'SF Mono',Monaco,Consolas,monospace;font-size:12px;}.drift-severity{display:inline-block;padding:2px 8px;border-radius:9999px;font-size:10px;font-weight:600;color:#fff;text-transform:uppercase;letter-spacing:.05em;}.cta-wrapper{margin:24px 0 0;text-align:center;}.cta-button{display:inline-block;padding:12px 24px;background:#111827;color:#fff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;}.cta-button:hover{background:#1f2937;}.footer{padding:16px 24px 24px;background:#f9fafb;border-top:1px solid #e5e7eb;text-align:center;}.timestamp{margin:0 0 12px;font-size:12px;color:#9ca3af;}.unsubscribe{margin:0;font-size:12px;color:#9ca3af;}.unsubscribe a{color:#6b7280;text-decoration:none;}.unsubscribe a:hover{color:#374151;text-decoration:underline;}";
    }
}