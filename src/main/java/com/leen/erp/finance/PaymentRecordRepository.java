package com.leen.erp.finance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentRecordRepository extends JpaRepository<PaymentRecord, Long> {
    List<PaymentRecord> findAllByOrderByIdDesc();

    List<PaymentRecord> findByPartyIdAndPartyTypeOrderByIdDesc(Long partyId, String partyType);
}
