package com.leen.erp.platform.audit;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditLogRepository repository;

    public void log(String module, String action, String targetType, Long targetId, String summary) {
        log(module, action, targetType, targetId, summary, null);
    }

    public void log(String module, String action, String targetType, Long targetId, String summary, String detail) {
        AuditLog log = new AuditLog();
        log.setModule(module);
        log.setAction(action);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setSummary(summary);
        log.setDetail(detail);
        repository.save(log);
    }

    @Transactional(readOnly = true)
    public List<AuditLog> list(String module, String keyword, int limit) {
        int size = Math.max(1, Math.min(limit, 500));
        return repository.search(module, keyword, PageRequest.of(0, size));
    }
}
