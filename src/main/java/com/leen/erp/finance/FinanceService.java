package com.leen.erp.finance;

import com.leen.erp.common.BizException;
import com.leen.erp.common.MoneyUtils;
import com.leen.erp.platform.audit.AuditService;
import com.leen.erp.platform.sequence.SequenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FinanceService {
    private static final Set<String> METHODS = Set.of("BANK", "CASH", "WECHAT", "ALIPAY", "OTHER");
    private final ReceivableRepository receivableRepository;
    private final PayableRepository payableRepository;
    private final PaymentRecordRepository paymentRecordRepository;
    private final LedgerService ledgerService;
    private final SequenceService sequenceService;
    private final AuditService auditService;

    @Transactional
    public Receivable createReceivable(Long customerId, String customerName, BigDecimal amount, LocalDate invoiceDate,
                                       LocalDate dueDate, String sourceType, Long sourceId, String sourceNo, String remark) {
        return receivableRepository.findBySourceTypeAndSourceId(sourceType, sourceId).orElseGet(() -> {
            Receivable ar = new Receivable();
            ar.setArNo(sequenceService.next("AR"));
            ar.setCustomerId(customerId);
            ar.setCustomerName(customerName);
            ar.setSourceType(sourceType);
            ar.setSourceId(sourceId);
            ar.setSourceNo(sourceNo);
            ar.setInvoiceDate(invoiceDate);
            ar.setDueDate(dueDate);
            ar.setAmount(MoneyUtils.money(amount));
            ar.setPaidAmount(MoneyUtils.ZERO);
            ar.setStatus("UNPAID");
            ar.setRemark(remark);
            return receivableRepository.save(ar);
        });
    }

    @Transactional
    public Payable createPayable(Long supplierId, String supplierName, BigDecimal amount, LocalDate invoiceDate,
                                 LocalDate dueDate, String sourceType, Long sourceId, String sourceNo, String remark) {
        return payableRepository.findBySourceTypeAndSourceId(sourceType, sourceId).orElseGet(() -> {
            Payable ap = new Payable();
            ap.setApNo(sequenceService.next("AP"));
            ap.setSupplierId(supplierId);
            ap.setSupplierName(supplierName);
            ap.setSourceType(sourceType);
            ap.setSourceId(sourceId);
            ap.setSourceNo(sourceNo);
            ap.setInvoiceDate(invoiceDate);
            ap.setDueDate(dueDate);
            ap.setAmount(MoneyUtils.money(amount));
            ap.setPaidAmount(MoneyUtils.ZERO);
            ap.setStatus("UNPAID");
            ap.setRemark(remark);
            return payableRepository.save(ap);
        });
    }

    @Transactional
    public ReceivableView receive(Long receivableId, BigDecimal amount, LocalDate paymentDate, String method, String referenceNo, String remark) {
        Receivable ar = receivableRepository.findById(receivableId).orElseThrow(() -> BizException.notFound("应收单不存在"));
        BigDecimal payAmount = validateSettlement(ar.getAmount().subtract(ar.getPaidAmount()), ar.getStatus(), amount, paymentDate, method);
        LocalDate date = paymentDate == null ? LocalDate.now() : paymentDate;
        ar.setPaidAmount(MoneyUtils.money(ar.getPaidAmount().add(payAmount)));
        ar.setStatus(ar.getPaidAmount().compareTo(ar.getAmount()) >= 0 ? "PAID" : "PARTIAL");
        receivableRepository.save(ar);

        PaymentRecord record = new PaymentRecord();
        record.setPaymentNo(sequenceService.next("RC"));
        record.setDirection("RECEIPT");
        record.setPartyType("CUSTOMER");
        record.setPartyId(ar.getCustomerId());
        record.setPartyName(ar.getCustomerName());
        record.setSourceType("AR");
        record.setSourceId(ar.getId());
        record.setSourceNo(ar.getArNo());
        record.setAmount(payAmount);
        record.setMethod(method);
        record.setPaymentDate(date);
        record.setReferenceNo(referenceNo);
        record.setRemark(remark);
        paymentRecordRepository.save(record);

        ledgerService.post(date, "RECEIPT", record.getId(), record.getPaymentNo(), "收到货款：" + ar.getCustomerName() + " / " + ar.getSourceNo(),
                List.of(ledgerService.debit(Account.BANK, payAmount, "银行收款"),
                        ledgerService.credit(Account.AR, payAmount, "核销应收账款 " + ar.getArNo())));
        auditService.log("财务核算", "RECEIVE_PAYMENT", "AR", ar.getId(),
                "应收账款 " + ar.getArNo() + " 收款 ¥" + payAmount + "，客户：" + ar.getCustomerName());
        return toReceivableView(ar, LocalDate.now());
    }

    @Transactional
    public PayableView pay(Long payableId, BigDecimal amount, LocalDate paymentDate, String method, String referenceNo, String remark) {
        Payable ap = payableRepository.findById(payableId).orElseThrow(() -> BizException.notFound("应付单不存在"));
        BigDecimal payAmount = validateSettlement(ap.getAmount().subtract(ap.getPaidAmount()), ap.getStatus(), amount, paymentDate, method);
        LocalDate date = paymentDate == null ? LocalDate.now() : paymentDate;
        ap.setPaidAmount(MoneyUtils.money(ap.getPaidAmount().add(payAmount)));
        ap.setStatus(ap.getPaidAmount().compareTo(ap.getAmount()) >= 0 ? "PAID" : "PARTIAL");
        payableRepository.save(ap);

        PaymentRecord record = new PaymentRecord();
        record.setPaymentNo(sequenceService.next("PY"));
        record.setDirection("PAYMENT");
        record.setPartyType("SUPPLIER");
        record.setPartyId(ap.getSupplierId());
        record.setPartyName(ap.getSupplierName());
        record.setSourceType("AP");
        record.setSourceId(ap.getId());
        record.setSourceNo(ap.getApNo());
        record.setAmount(payAmount);
        record.setMethod(method);
        record.setPaymentDate(date);
        record.setReferenceNo(referenceNo);
        record.setRemark(remark);
        paymentRecordRepository.save(record);

        ledgerService.post(date, "PAYMENT", record.getId(), record.getPaymentNo(), "支付货款：" + ap.getSupplierName() + " / " + ap.getSourceNo(),
                List.of(ledgerService.debit(Account.AP, payAmount, "核销应付账款 " + ap.getApNo()),
                        ledgerService.credit(Account.BANK, payAmount, "银行付款")));
        auditService.log("财务核算", "PAY_PAYABLE", "AP", ap.getId(),
                "应付账款 " + ap.getApNo() + " 付款 ¥" + payAmount + "，供应商：" + ap.getSupplierName());
        return toPayableView(ap, LocalDate.now());
    }

    private BigDecimal validateSettlement(BigDecimal remaining, String status, BigDecimal amount, LocalDate paymentDate, String method) {
        if ("PAID".equals(status)) {
            throw BizException.conflict("该单据已结清，无需重复操作");
        }
        BigDecimal value = MoneyUtils.money(amount);
        if (value.signum() <= 0) {
            throw new BizException("金额必须大于 0");
        }
        if (value.compareTo(remaining) > 0) {
            throw new BizException("金额不能超过未结金额 ¥" + MoneyUtils.money(remaining));
        }
        if (paymentDate != null && paymentDate.isAfter(LocalDate.now())) {
            throw new BizException("收付款日期不能晚于今天");
        }
        if (!METHODS.contains(method)) {
            throw new BizException("结算方式不合法");
        }
        return value;
    }

    @Transactional(readOnly = true)
    public List<ReceivableView> receivables(String status, String keyword) {
        LocalDate today = LocalDate.now();
        return receivableRepository.findAllByOrderByIdDesc().stream()
                .filter(r -> !StringUtils.hasText(keyword) || matches(r.getArNo(), keyword) || matches(r.getCustomerName(), keyword)
                        || matches(r.getSourceNo(), keyword))
                .map(r -> toReceivableView(r, today))
                .filter(v -> !StringUtils.hasText(status) || v.displayStatus().equals(status))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PayableView> payables(String status, String keyword) {
        LocalDate today = LocalDate.now();
        return payableRepository.findAllByOrderByIdDesc().stream()
                .filter(p -> !StringUtils.hasText(keyword) || matches(p.getApNo(), keyword) || matches(p.getSupplierName(), keyword)
                        || matches(p.getSourceNo(), keyword))
                .map(p -> toPayableView(p, today))
                .filter(v -> !StringUtils.hasText(status) || v.displayStatus().equals(status))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ReceivableView> receivablesByCustomer(Long customerId) {
        LocalDate today = LocalDate.now();
        return receivableRepository.findByCustomerIdOrderByIdDesc(customerId).stream().map(r -> toReceivableView(r, today)).toList();
    }

    @Transactional(readOnly = true)
    public Receivable getReceivable(Long id) {
        return receivableRepository.findById(id).orElseThrow(() -> BizException.notFound("应收单不存在"));
    }

    @Transactional(readOnly = true)
    public Payable getPayable(Long id) {
        return payableRepository.findById(id).orElseThrow(() -> BizException.notFound("应付单不存在"));
    }

    @Transactional(readOnly = true)
    public List<PaymentView> payments(String direction, String keyword, int limit) {
        int size = Math.max(1, Math.min(limit, 500));
        return paymentRecordRepository.findAllByOrderByIdDesc().stream()
                .filter(p -> !StringUtils.hasText(direction) || p.getDirection().equals(direction))
                .filter(p -> !StringUtils.hasText(keyword) || matches(p.getPaymentNo(), keyword) || matches(p.getPartyName(), keyword)
                        || matches(p.getSourceNo(), keyword) || matches(p.getReferenceNo(), keyword))
                .sorted(Comparator.comparing(PaymentRecord::getPaymentDate).reversed().thenComparing(PaymentRecord::getId, Comparator.reverseOrder()))
                .limit(size)
                .map(this::toPaymentView)
                .toList();
    }

    @Transactional(readOnly = true)
    public FinanceOverview overview() {
        LocalDate today = LocalDate.now();
        YearMonth currentMonth = YearMonth.from(today);
        List<Receivable> ars = receivableRepository.findAllByOrderByIdDesc();
        List<Payable> aps = payableRepository.findAllByOrderByIdDesc();
        List<PaymentRecord> payments = paymentRecordRepository.findAllByOrderByIdDesc();

        BigDecimal arOutstanding = BigDecimal.ZERO;
        BigDecimal overdueAr = BigDecimal.ZERO;
        Map<String, BigDecimal> agingAmount = new LinkedHashMap<>();
        Map<String, Integer> agingCount = new LinkedHashMap<>();
        List<String> agingLabels = List.of("未到期", "逾期 1-30 天", "逾期 31-60 天", "逾期 61-90 天", "逾期 90 天以上");
        agingLabels.forEach(l -> {
            agingAmount.put(l, BigDecimal.ZERO);
            agingCount.put(l, 0);
        });
        for (Receivable ar : ars) {
            BigDecimal remaining = ar.getAmount().subtract(ar.getPaidAmount());
            if (remaining.signum() <= 0) {
                continue;
            }
            arOutstanding = arOutstanding.add(remaining);
            long overdueDays = ChronoUnit.DAYS.between(ar.getDueDate(), today);
            String bucket = agingBucket(overdueDays);
            agingAmount.put(bucket, agingAmount.get(bucket).add(remaining));
            agingCount.put(bucket, agingCount.get(bucket) + 1);
            if (overdueDays > 0) {
                overdueAr = overdueAr.add(remaining);
            }
        }
        BigDecimal apOutstanding = BigDecimal.ZERO;
        BigDecimal overdueAp = BigDecimal.ZERO;
        for (Payable ap : aps) {
            BigDecimal remaining = ap.getAmount().subtract(ap.getPaidAmount());
            if (remaining.signum() <= 0) {
                continue;
            }
            apOutstanding = apOutstanding.add(remaining);
            if (ap.getDueDate().isBefore(today)) {
                overdueAp = overdueAp.add(remaining);
            }
        }
        BigDecimal receivedThisMonth = BigDecimal.ZERO;
        BigDecimal paidThisMonth = BigDecimal.ZERO;
        for (PaymentRecord p : payments) {
            if (YearMonth.from(p.getPaymentDate()).equals(currentMonth)) {
                if ("RECEIPT".equals(p.getDirection())) {
                    receivedThisMonth = receivedThisMonth.add(p.getAmount());
                } else {
                    paidThisMonth = paidThisMonth.add(p.getAmount());
                }
            }
        }
        Map<YearMonth, BigDecimal[]> flow = new LinkedHashMap<>();
        for (int i = 5; i >= 0; i--) {
            flow.put(currentMonth.minusMonths(i), new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        }
        for (PaymentRecord p : payments) {
            YearMonth ym = YearMonth.from(p.getPaymentDate());
            if (flow.containsKey(ym)) {
                if ("RECEIPT".equals(p.getDirection())) {
                    flow.get(ym)[0] = flow.get(ym)[0].add(p.getAmount());
                } else {
                    flow.get(ym)[1] = flow.get(ym)[1].add(p.getAmount());
                }
            }
        }
        DateTimeFormatter monthFormatter = DateTimeFormatter.ofPattern("yyyy-MM");
        List<CashflowPoint> cashflow = flow.entrySet().stream()
                .map(e -> new CashflowPoint(e.getKey().format(monthFormatter), MoneyUtils.money(e.getValue()[0]),
                        MoneyUtils.money(e.getValue()[1]), MoneyUtils.money(e.getValue()[0].subtract(e.getValue()[1]))))
                .toList();
        List<AgingBucket> aging = agingLabels.stream()
                .map(l -> new AgingBucket(l, MoneyUtils.money(agingAmount.get(l)), agingCount.get(l))).toList();
        return new FinanceOverview(MoneyUtils.money(arOutstanding), MoneyUtils.money(apOutstanding), MoneyUtils.money(overdueAr),
                MoneyUtils.money(overdueAp), MoneyUtils.money(receivedThisMonth), MoneyUtils.money(paidThisMonth),
                MoneyUtils.money(ledgerService.accountBalance(Account.BANK)), aging, cashflow,
                (int) ars.stream().filter(r -> r.getAmount().subtract(r.getPaidAmount()).signum() > 0).count(),
                (int) aps.stream().filter(p -> p.getAmount().subtract(p.getPaidAmount()).signum() > 0).count());
    }

    private String agingBucket(long overdueDays) {
        if (overdueDays <= 0) {
            return "未到期";
        }
        if (overdueDays <= 30) {
            return "逾期 1-30 天";
        }
        if (overdueDays <= 60) {
            return "逾期 31-60 天";
        }
        if (overdueDays <= 90) {
            return "逾期 61-90 天";
        }
        return "逾期 90 天以上";
    }

    private ReceivableView toReceivableView(Receivable r, LocalDate today) {
        BigDecimal remaining = MoneyUtils.money(r.getAmount().subtract(r.getPaidAmount()));
        long overdue = "PAID".equals(r.getStatus()) ? 0 : Math.max(0, ChronoUnit.DAYS.between(r.getDueDate(), today));
        String display = "PAID".equals(r.getStatus()) ? "PAID" : (overdue > 0 ? "OVERDUE" : r.getStatus());
        return new ReceivableView(r.getId(), r.getArNo(), r.getCustomerId(), r.getCustomerName(), r.getSourceType(), r.getSourceNo(),
                r.getInvoiceDate(), r.getDueDate(), MoneyUtils.money(r.getAmount()), MoneyUtils.money(r.getPaidAmount()), remaining,
                r.getStatus(), display, (int) overdue, r.getRemark(), r.getCreatedAt());
    }

    private PayableView toPayableView(Payable p, LocalDate today) {
        BigDecimal remaining = MoneyUtils.money(p.getAmount().subtract(p.getPaidAmount()));
        long overdue = "PAID".equals(p.getStatus()) ? 0 : Math.max(0, ChronoUnit.DAYS.between(p.getDueDate(), today));
        String display = "PAID".equals(p.getStatus()) ? "PAID" : (overdue > 0 ? "OVERDUE" : p.getStatus());
        return new PayableView(p.getId(), p.getApNo(), p.getSupplierId(), p.getSupplierName(), p.getSourceType(), p.getSourceNo(),
                p.getInvoiceDate(), p.getDueDate(), MoneyUtils.money(p.getAmount()), MoneyUtils.money(p.getPaidAmount()), remaining,
                p.getStatus(), display, (int) overdue, p.getRemark(), p.getCreatedAt());
    }

    private PaymentView toPaymentView(PaymentRecord p) {
        return new PaymentView(p.getId(), p.getPaymentNo(), p.getDirection(), p.getPartyType(), p.getPartyId(), p.getPartyName(),
                p.getSourceType(), p.getSourceNo(), MoneyUtils.money(p.getAmount()), p.getMethod(), p.getPaymentDate(),
                p.getReferenceNo(), p.getRemark(), p.getCreatedBy());
    }

    private boolean matches(String source, String keyword) {
        return source != null && source.toLowerCase().contains(keyword.toLowerCase());
    }

    public record ReceivableView(Long id, String arNo, Long customerId, String customerName, String sourceType, String sourceNo,
                                 LocalDate invoiceDate, LocalDate dueDate, BigDecimal amount, BigDecimal paidAmount,
                                 BigDecimal remainingAmount, String status, String displayStatus, int overdueDays,
                                 String remark, java.time.LocalDateTime createdAt) {
    }

    public record PayableView(Long id, String apNo, Long supplierId, String supplierName, String sourceType, String sourceNo,
                              LocalDate invoiceDate, LocalDate dueDate, BigDecimal amount, BigDecimal paidAmount,
                              BigDecimal remainingAmount, String status, String displayStatus, int overdueDays,
                              String remark, java.time.LocalDateTime createdAt) {
    }

    public record PaymentView(Long id, String paymentNo, String direction, String partyType, Long partyId, String partyName,
                              String sourceType, String sourceNo, BigDecimal amount, String method, LocalDate paymentDate,
                              String referenceNo, String remark, String operator) {
    }

    public record AgingBucket(String label, BigDecimal amount, int count) {
    }

    public record CashflowPoint(String month, BigDecimal inflow, BigDecimal outflow, BigDecimal net) {
    }

    public record FinanceOverview(BigDecimal arOutstanding, BigDecimal apOutstanding, BigDecimal overdueAr, BigDecimal overdueAp,
                                  BigDecimal receivedThisMonth, BigDecimal paidThisMonth, BigDecimal bankBalance,
                                  List<AgingBucket> aging, List<CashflowPoint> cashflow, int receivableCount, int payableCount) {
    }
}
