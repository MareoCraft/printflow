package com.printflow.audit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public void record(Long shopId, String actorType, Long actorId, String action,
                       String resourceType, String resourceId, String detailsJson, String ipAddress) {
        AuditLog entry = new AuditLog();
        entry.setShopId(shopId);
        entry.setActorType(actorType);
        entry.setActorId(actorId);
        entry.setAction(action);
        entry.setResourceType(resourceType);
        entry.setResourceId(resourceId);
        entry.setDetailsJson(detailsJson);
        entry.setIpAddress(ipAddress);
        auditLogRepository.save(entry);
    }
}
