package com.pulseguard.monitor;

import com.pulseguard.auth.UserEntity;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.monitor.MonitorDtos.BatchCreateMonitorsRequest;
import com.pulseguard.monitor.MonitorDtos.BatchCreateMonitorsResponse;
import com.pulseguard.monitor.MonitorDtos.CreateMonitorRequest;
import com.pulseguard.monitor.MonitorDtos.MonitorDetailDto;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class MonitorBatchService {

    private static final int MAX_BATCH_SIZE = 5;
    private static final int MAX_STACK_NAME_LENGTH = 80;

    private final MonitorService monitorService;
    private final MonitorRepository monitorRepository;
    private final EntityManager entityManager;

    public MonitorBatchService(MonitorService monitorService, MonitorRepository monitorRepository, EntityManager entityManager) {
        this.monitorService = monitorService;
        this.monitorRepository = monitorRepository;
        this.entityManager = entityManager;
    }

    @Transactional
    public BatchCreateMonitorsResponse createBatch(UUID userId, BatchCreateMonitorsRequest request) {
        validateRequest(request);
        UserEntity user = userId == null ? null : entityManager.find(UserEntity.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null) {
            throw new PulseGuardException(ErrorCode.NOT_FOUND, "User not found");
        }
        List<CreateMonitorRequest> endpoints = request.endpoints();
        if (monitorRepository.countByUserId(userId) + endpoints.size() > user.getMonitorQuota()) {
            throw new PulseGuardException(ErrorCode.QUOTA_EXCEEDED, "Monitor quota exceeded (" + user.getMonitorQuota() + " max)");
        }

        List<MonitorDetailDto> created = new ArrayList<>(endpoints.size());
        for (int i = 0; i < endpoints.size(); i++) {
            try {
                created.add(monitorService.create(userId, endpoints.get(i)));
            } catch (PulseGuardException ex) {
                throw withEndpointContext(i, ex);
            }
        }
        return new BatchCreateMonitorsResponse(List.copyOf(created));
    }

    private static void validateRequest(BatchCreateMonitorsRequest request) {
        if (request == null || request.endpoints() == null || request.endpoints().isEmpty())
            throw validation("endpoints", "At least one endpoint is required", "must not be empty");
        if (request.stackName() != null && request.stackName().length() > MAX_STACK_NAME_LENGTH)
            throw validation("stackName", "Stack name must be at most 80 characters", "size must be between 0 and 80");
        if (request.endpoints().size() > MAX_BATCH_SIZE)
            throw validation("endpoints", "At most 5 endpoints may be created per batch", "size must be between 1 and 5");
        if (request.endpoints().stream().anyMatch(Objects::isNull))
            throw validation("endpoints", "Endpoints must not contain null entries", "must not contain null entries");
    }

    private static PulseGuardException validation(String field, String detail, String fieldMessage) {
        return new PulseGuardException(ErrorCode.VALIDATION_FAILED, detail, Map.of(field, fieldMessage));
    }

    private static PulseGuardException withEndpointContext(int index, PulseGuardException ex) {
        String prefix = "endpoints[" + index + "].";
        if (ex.getErrorCode() == ErrorCode.SSRF_BLOCKED) {
            return new PulseGuardException(ErrorCode.SSRF_BLOCKED, ex.getMessage(), Map.of(prefix + "targetUrl", ex.getMessage()));
        }
        if (ex.getErrorCode() == ErrorCode.VALIDATION_FAILED && !ex.getFieldErrors().isEmpty()) {
            Map<String, String> indexed = new LinkedHashMap<>();
            ex.getFieldErrors().forEach((field, msg) -> indexed.put(prefix + field, msg));
            return new PulseGuardException(ErrorCode.VALIDATION_FAILED, ex.getMessage(), indexed);
        }
        return ex;
    }
}
