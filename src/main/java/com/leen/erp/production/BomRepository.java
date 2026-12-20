package com.leen.erp.production;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BomRepository extends JpaRepository<Bom, Long> {
    List<Bom> findAllByOrderByIdDesc();

    boolean existsByCodeAndVersion(String code, String version);
}
