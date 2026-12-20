package com.leen.erp.finance;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/finance")
@RequiredArgsConstructor
public class FinanceController {
    private final FinanceService financeService;
    private final LedgerService ledgerService;

    @GetMapping("/receivables")
    @PreAuthorize("hasAuthority('finance:view')")
    public List<FinanceService.ReceivableView> receivables(@RequestParam(required = false) String status,
                                                           @RequestParam(required = false) String keyword) {
        return financeService.receivables(status, keyword);
    }

    @PostMapping("/receivables/{id}/receipts")
    @PreAuthorize("hasAuthority('finance:manage')")
    public FinanceService.ReceivableView receive(@PathVariable Long id, @Valid @RequestBody SettlementRequest request) {
        return financeService.receive(id, request.amount(), request.paymentDate(), request.method(), request.referenceNo(), request.remark());
    }

    @GetMapping("/payables")
    @PreAuthorize("hasAuthority('finance:view')")
    public List<FinanceService.PayableView> payables(@RequestParam(required = false) String status,
                                                     @RequestParam(required = false) String keyword) {
        return financeService.payables(status, keyword);
    }

    @PostMapping("/payables/{id}/payments")
    @PreAuthorize("hasAuthority('finance:manage')")
    public FinanceService.PayableView pay(@PathVariable Long id, @Valid @RequestBody SettlementRequest request) {
        return financeService.pay(id, request.amount(), request.paymentDate(), request.method(), request.referenceNo(), request.remark());
    }

    @GetMapping("/payments")
    @PreAuthorize("hasAuthority('finance:view')")
    public List<FinanceService.PaymentView> payments(@RequestParam(required = false) String direction,
                                                     @RequestParam(required = false) String keyword,
                                                     @RequestParam(defaultValue = "300") int limit) {
        return financeService.payments(direction, keyword, limit);
    }

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('finance:view')")
    public FinanceService.FinanceOverview overview() {
        return financeService.overview();
    }

    @GetMapping("/journal-entries")
    @PreAuthorize("hasAuthority('finance:view')")
    public List<LedgerService.EntryView> entries(@RequestParam(defaultValue = "150") int limit) {
        return ledgerService.entries(limit);
    }

    @GetMapping("/accounts")
    @PreAuthorize("hasAuthority('finance:view')")
    public List<LedgerService.AccountBalance> accounts() {
        return ledgerService.accountBalances();
    }

    public record SettlementRequest(@NotNull(message = "请填写结算金额") @DecimalMin(value = "0.01", message = "结算金额必须大于 0") BigDecimal amount,
                                    LocalDate paymentDate,
                                    @NotBlank(message = "请选择结算方式") String method,
                                    String referenceNo, String remark) {
    }
}
