package com.pulseguard.checker;

import com.pulseguard.checker.CheckResultEntity.CheckOutcome;
import com.pulseguard.checker.SafeHttpProber.ProbeOutcome;
import com.pulseguard.checker.SafeHttpProber.ProbeRequest;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.common.SsrfGuard;
import com.pulseguard.monitor.MonitorEntity.JourneyStep;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class JourneyStepRunner {

    private final SsrfGuard ssrfGuard;

    public JourneyStepRunner(SsrfGuard ssrfGuard) {
        this.ssrfGuard = ssrfGuard;
    }

    public List<JourneyStep> validateSteps(List<JourneyStep> rawSteps) {
        if (rawSteps == null || rawSteps.isEmpty()) {
            return List.of();
        }
        if (rawSteps.size() > 5) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Maximum 5 chained journey steps allowed");
        }
        List<JourneyStep> clean = new ArrayList<>();
        for (int i = 0; i < rawSteps.size(); i++) {
            JourneyStep step = rawSteps.get(i);
            String url = step.targetUrl() == null ? "" : step.targetUrl().trim();
            ssrfGuard.validateAndResolve(url);
            String method = (step.httpMethod() == null || step.httpMethod().isBlank())
                    ? "GET" : step.httpMethod().trim().toUpperCase(Locale.ROOT);
            if (!"GET".equals(method) && !"POST".equals(method)) {
                throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Journey step method must be GET or POST");
            }
            String name = (step.name() == null || step.name().isBlank())
                    ? ("Step " + (i + 1)) : step.name().trim();
            Integer expected = step.expectedStatus() == null ? 200 : step.expectedStatus();
            clean.add(new JourneyStep(name.length() <= 60 ? name : name.substring(0, 60),
                    url, method, "POST".equals(method) ? step.requestBody() : null, expected));
        }
        return clean;
    }

    public ProbeOutcome executeRemainingSteps(
            SafeHttpProber prober,
            ProbeOutcome primaryOutcome,
            List<JourneyStep> steps,
            Map<String, String> headers,
            int timeoutMs,
            int degradedMs) {
        if (steps == null || steps.isEmpty() || !isHealthyOutcome(primaryOutcome.outcome())) {
            return primaryOutcome;
        }
        int totalLatency = primaryOutcome.latencyMs();
        for (int i = 0; i < steps.size(); i++) {
            JourneyStep step = steps.get(i);
            ProbeOutcome stepOut = prober.probe(new ProbeRequest(
                    step.targetUrl(), step.httpMethod(), step.requestBody(),
                    headers, timeoutMs, degradedMs, false));
            totalLatency = Math.min(15_000, totalLatency + stepOut.latencyMs());
            boolean statusMatch = step.expectedStatus() == null
                    || (stepOut.statusCode() != null && step.expectedStatus().equals(stepOut.statusCode()));
            if (!isHealthyOutcome(stepOut.outcome()) || !statusMatch) {
                CheckOutcome failType = isHealthyOutcome(stepOut.outcome()) ? CheckOutcome.HTTP_ERROR : stepOut.outcome();
                String err = "JOURNEY_STEP_" + (i + 1) + "_" + (stepOut.errorCode() != null ? stepOut.errorCode() : "STATUS");
                return new ProbeOutcome(failType, stepOut.statusCode(), totalLatency,
                        primaryOutcome.sslDaysRemaining(), err, null, false, stepOut.checkedAt(),
                        primaryOutcome.sslIssuer(), primaryOutcome.sslExpiresAt());
            }
        }
        CheckOutcome finalOutcome = totalLatency >= degradedMs ? CheckOutcome.DEGRADED_LATENCY : primaryOutcome.outcome();
        String finalCode = finalOutcome == CheckOutcome.DEGRADED_LATENCY ? "DEGRADED_LATENCY" : primaryOutcome.errorCode();
        return new ProbeOutcome(finalOutcome, primaryOutcome.statusCode(), totalLatency,
                primaryOutcome.sslDaysRemaining(), finalCode, primaryOutcome.parsedJson(),
                primaryOutcome.nonJsonBody(), primaryOutcome.checkedAt(),
                primaryOutcome.sslIssuer(), primaryOutcome.sslExpiresAt());
    }

    private static boolean isHealthyOutcome(CheckOutcome outcome) {
        return outcome == CheckOutcome.SUCCESS || outcome == CheckOutcome.DEGRADED_LATENCY;
    }
}
