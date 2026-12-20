package com.leen.erp.masterdata;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PartnerRepository extends JpaRepository<Partner, Long> {
    boolean existsByCode(String code);

    Optional<Partner> findByCode(String code);

    List<Partner> findAllByOrderByIdAsc();
}
