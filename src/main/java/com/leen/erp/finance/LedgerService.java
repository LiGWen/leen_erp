package com.leen.erp.finance;

import com.leen.erp.common.BizException;
import com.leen.erp.common.MoneyUtils;
import com.leen.erp.platform.sequence.SequenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class LedgerService {
    private final JournalEntryRepository entryRepository;
    private final JournalLineRepository lineRepository;
    private final SequenceService sequenceService;

    /**
     * 复式记账过账。所有金额保留两位小数，借贷不平将直接拒绝，保证账务一致性。
     */
    @Transactional
    public JournalEntry post(LocalDate entryDate, String sourceType, Long sourceId, String sourceNo, String description, List<Line> lines) {
        List<Line> valid = lines.stream()
                .filter(l -> MoneyUtils.money(l.debit()).signum() != 0 || MoneyUtils.money(l.credit()).signum() != 0)
                .toList();
        if (valid.isEmpty()) {
            return null;
        }
        BigDecimal debitTotal = valid.stream().map(l -> MoneyUtils.money(l.debit())).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal creditTotal = valid.stream().map(l -> MoneyUtils.money(l.credit())).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (debitTotal.compareTo(creditTotal) != 0) {
            throw new BizException("凭证借贷不平：借方 " + debitTotal + "，贷方 " + creditTotal);
        }
        JournalEntry entry = new JournalEntry();
        entry.setEntryNo(sequenceService.next("JE"));
        entry.setEntryDate(entryDate);
        entry.setSourceType(sourceType);
        entry.setSourceId(sourceId);
        entry.setSourceNo(sourceNo);
        entry.setDescription(description);
        entryRepository.save(entry);
        List<JournalLine> entities = new ArrayList<>();
        for (Line line : valid) {
            JournalLine entity = new JournalLine();
            entity.setEntryId(entry.getId());
            entity.setAccountCode(line.account().getCode());
            entity.setAccountName(line.account().getTitle());
            entity.setDescription(line.description());
            entity.setDebit(MoneyUtils.money(line.debit()));
            entity.setCredit(MoneyUtils.money(line.credit()));
            entities.add(entity);
        }
        lineRepository.saveAll(entities);
        return entry;
    }

    public Line debit(Account account, BigDecimal amount, String description) {
        return new Line(account, MoneyUtils.money(amount), BigDecimal.ZERO, description);
    }

    public Line credit(Account account, BigDecimal amount, String description) {
        return new Line(account, BigDecimal.ZERO, MoneyUtils.money(amount), description);
    }

    @Transactional(readOnly = true)
    public List<EntryView> entries(int limit) {
        int size = Math.max(1, Math.min(limit, 300));
        List<JournalEntry> entries = entryRepository.latest(PageRequest.of(0, size));
        if (entries.isEmpty()) {
            return List.of();
        }
        List<Long> ids = entries.stream().map(JournalEntry::getId).toList();
        Map<Long, List<JournalLine>> grouped = new LinkedHashMap<>();
        for (JournalLine line : lineRepository.findByEntryIdIn(ids)) {
            grouped.computeIfAbsent(line.getEntryId(), k -> new ArrayList<>()).add(line);
        }
        return entries.stream().map(e -> new EntryView(e.getId(), e.getEntryNo(), e.getEntryDate(), e.getSourceType(),
                e.getSourceNo(), e.getDescription(), grouped.getOrDefault(e.getId(), List.of()).stream()
                .map(l -> new LineView(l.getAccountCode(), l.getAccountName(), l.getDescription(), l.getDebit(), l.getCredit())).toList())).toList();
    }

    @Transactional(readOnly = true)
    public List<AccountBalance> accountBalances() {
        Map<String, BigDecimal[]> sums = new LinkedHashMap<>();
        for (Account account : Account.values()) {
            sums.put(account.getCode(), new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        }
        for (JournalLine line : lineRepository.findAll()) {
            BigDecimal[] pair = sums.computeIfAbsent(line.getAccountCode(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            pair[0] = pair[0].add(MoneyUtils.nz(line.getDebit()));
            pair[1] = pair[1].add(MoneyUtils.nz(line.getCredit()));
        }
        List<AccountBalance> result = new ArrayList<>();
        for (Account account : Account.values()) {
            BigDecimal[] pair = sums.get(account.getCode());
            BigDecimal debit = MoneyUtils.money(pair[0]);
            BigDecimal credit = MoneyUtils.money(pair[1]);
            BigDecimal net = debit.subtract(credit);
            BigDecimal balance = "CREDIT".equals(account.getNormalSide()) ? net.negate() : net;
            result.add(new AccountBalance(account.getCode(), account.getTitle(), account.getType(), account.getNormalSide(),
                    debit, credit, balance));
        }
        result.sort(Comparator.comparing(AccountBalance::code));
        return result;
    }

    @Transactional(readOnly = true)
    public BigDecimal accountBalance(Account account) {
        return accountBalances().stream().filter(a -> a.code().equals(account.getCode())).findFirst()
                .map(AccountBalance::balance).orElse(BigDecimal.ZERO);
    }

    public record Line(Account account, BigDecimal debit, BigDecimal credit, String description) {
    }

    public record LineView(String accountCode, String accountName, String description, BigDecimal debit, BigDecimal credit) {
    }

    public record EntryView(Long id, String entryNo, LocalDate entryDate, String sourceType, String sourceNo,
                            String description, List<LineView> lines) {
    }

    public record AccountBalance(String code, String name, String type, String normalSide, BigDecimal debitTotal,
                                 BigDecimal creditTotal, BigDecimal balance) {
    }
}
