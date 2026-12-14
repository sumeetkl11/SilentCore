package com.pulseguard.monitor;

import com.pulseguard.checker.CheckRollupEntity;
import com.pulseguard.checker.CheckRollupRepository;
import com.pulseguard.incident.IncidentEntity;
import com.pulseguard.incident.IncidentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class MonitorSlaService {

    public record DailySlaBucket(LocalDate day, int totalChecks, int successChecks, double uptimePercent, int maxP95LatencyMs) {}

    public record SlaReportDto(
            UUID monitorId,
            int windowDays,
            int totalChecks,
            int successChecks,
            double uptimePercent,
            int avgP95LatencyMs,
            int maxP95LatencyMs,
            long incidentCount,
            List<DailySlaBucket> dailyBuckets
    ) {
    }

    private final CheckRollupRepository rollupRepository;
    private final IncidentRepository incidentRepository;

    public MonitorSlaService(CheckRollupRepository rollupRepository, IncidentRepository incidentRepository) {
        this.rollupRepository = rollupRepository;
        this.incidentRepository = incidentRepository;
    }

    @Transactional(readOnly = true)
    public SlaReportDto computeReport(MonitorEntity monitor, int requestedDays) {
        int days = requestedDays >= 90 ? 90 : (requestedDays >= 30 ? 30 : 7);
        Instant since = Instant.now().truncatedTo(ChronoUnit.HOURS).minus(days, ChronoUnit.DAYS);
        List<CheckRollupEntity> rollups = rollupRepository
                .findByMonitorIdAndBucketHourGreaterThanEqualOrderByBucketHourAsc(monitor.getId(), since);

        int total = 0;
        int ok = 0;
        long p95Sum = 0;
        int maxP95 = 0;
        Map<LocalDate, int[]> byDay = new LinkedHashMap<>();

        for (CheckRollupEntity r : rollups) {
            total += r.getTotalChecks();
            ok += r.getSuccessChecks();
            p95Sum += r.getP95LatencyMs();
            if (r.getP95LatencyMs() > maxP95) maxP95 = r.getP95LatencyMs();

            LocalDate d = r.getBucketHour().atOffset(ZoneOffset.UTC).toLocalDate();
            int[] acc = byDay.computeIfAbsent(d, ignored -> new int[3]);
            acc[0] += r.getTotalChecks();
            acc[1] += r.getSuccessChecks();
            acc[2] = Math.max(acc[2], r.getP95LatencyMs());
        }

        double uptimePct = total == 0 ? 100.0 : Math.round((ok * 10_000.0) / total) / 100.0;
        int avgP95 = rollups.isEmpty() ? 0 : (int) (p95Sum / rollups.size());
        long incidents = (monitor.getWorkspaceId() != null
                ? incidentRepository.findByWorkspaceIdOrderByOpenedAtDesc(monitor.getWorkspaceId())
                : incidentRepository.findByUserIdOrderByOpenedAtDesc(monitor.getUserId()))
                .stream()
                .filter(i -> monitor.getId().equals(i.getMonitorId()) && !i.getOpenedAt().isBefore(since))
                .count();

        List<DailySlaBucket> buckets = new ArrayList<>();
        byDay.forEach((day, acc) -> {
            double dayPct = acc[0] == 0 ? 100.0 : Math.round((acc[1] * 10_000.0) / acc[0]) / 100.0;
            buckets.add(new DailySlaBucket(day, acc[0], acc[1], dayPct, acc[2]));
        });

        return new SlaReportDto(monitor.getId(), days, total, ok, uptimePct, avgP95, maxP95, incidents, buckets);
    }
}
