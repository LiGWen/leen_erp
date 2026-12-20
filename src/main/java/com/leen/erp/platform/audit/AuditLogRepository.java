package com.leen.erp.platform.audit;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    @Query("""
            select a from AuditLog a
            where (:module is null or :module = '' or a.module = :module)
              and (:keyword is null or :keyword = '' or lower(a.summary) like lower(concat('%', :keyword, '%'))
                   or lower(a.action) like lower(concat('%', :keyword, '%'))
                   or lower(a.createdBy) like lower(concat('%', :keyword, '%')))
            order by a.id desc
            """)
    List<AuditLog> search(@Param("module") String module, @Param("keyword") String keyword,
                          org.springframework.data.domain.Pageable pageable);
}
