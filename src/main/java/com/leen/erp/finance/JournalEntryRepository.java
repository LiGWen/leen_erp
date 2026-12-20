package com.leen.erp.finance;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, Long> {
    @Query("select e from JournalEntry e order by e.id desc")
    List<JournalEntry> latest(Pageable pageable);

    List<JournalEntry> findBySourceTypeAndSourceId(String sourceType, Long sourceId);

    @Query("select e from JournalEntry e where e.entryDate between :from and :to order by e.entryDate asc, e.id asc")
    List<JournalEntry> between(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
