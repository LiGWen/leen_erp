package com.leen.erp.finance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JournalLineRepository extends JpaRepository<JournalLine, Long> {
    List<JournalLine> findByEntryIdOrderByIdAsc(Long entryId);

    List<JournalLine> findByEntryIdIn(List<Long> entryIds);
}
