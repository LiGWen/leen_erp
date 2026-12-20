package com.leen.erp.platform.audit;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/audit-logs")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('system:manage')")
public class AuditController {
    private final AuditService auditService;

    @GetMapping
    public List<AuditLog> list(@RequestParam(required = false) String module,
                               @RequestParam(required = false) String keyword,
                               @RequestParam(defaultValue = "200") int limit) {
        return auditService.list(module, keyword, limit);
    }
}
