package com.pulseguard.common;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class RealtimeEventBus {

    private static final long SSE_TIMEOUT_MS = 300_000L;
    private static final int MAX_GLOBAL_EMITTERS = 200;

    public record RealtimeMonitorEvent(
            UUID workspaceId,
            UUID monitorId,
            String healthState,
            Integer sslDaysRemaining,
            String probeRegion,
            Instant occurredAt
    ) {
    }

    private final ConcurrentHashMap<UUID, CopyOnWriteArrayList<SseEmitter>> subscribers = new ConcurrentHashMap<>();
    private final AtomicInteger activeCount = new AtomicInteger(0);

    public SseEmitter subscribe(UUID workspaceId) {
        if (workspaceId == null || activeCount.get() >= MAX_GLOBAL_EMITTERS) {
            SseEmitter capped = new SseEmitter(1_000L);
            capped.complete();
            return capped;
        }
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        activeCount.incrementAndGet();
        List<SseEmitter> list = subscribers.computeIfAbsent(workspaceId, ignored -> new CopyOnWriteArrayList<>());
        list.add(emitter);
        Runnable remove = () -> {
            if (list.remove(emitter)) {
                activeCount.decrementAndGet();
            }
        };
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(ignored -> remove.run());
        try {
            emitter.send(SseEmitter.event().name("connected").data("ok"));
        } catch (IOException | IllegalStateException ignored) {
            remove.run();
        }
        return emitter;
    }

    public void publishMonitorUpdate(RealtimeMonitorEvent event) {
        if (event == null || event.workspaceId() == null) {
            return;
        }
        List<SseEmitter> list = subscribers.get(event.workspaceId());
        if (list == null || list.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().name("monitor-update").data(event));
            } catch (IOException | IllegalStateException ex) {
                if (list.remove(emitter)) {
                    activeCount.decrementAndGet();
                }
            }
        }
    }
}
