package com.leen.erp.platform.sequence;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 单据编号生成器，格式：前缀 + yyyyMMdd + 4 位流水，例如 SO20261220-0001。
 */
@Service
@RequiredArgsConstructor
public class SequenceService {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private final DocSequenceRepository repository;

    @Transactional
    public String next(String prefix) {
        String day = LocalDate.now().format(DAY);
        String key = prefix + "-" + day;
        DocSequence sequence = repository.findForUpdate(key).orElseGet(() -> {
            DocSequence created = new DocSequence();
            created.setSeqKey(key);
            created.setCurrentValue(0L);
            return created;
        });
        sequence.setCurrentValue(sequence.getCurrentValue() + 1);
        repository.saveAndFlush(sequence);
        return prefix + day + "-" + String.format("%04d", sequence.getCurrentValue());
    }
}
