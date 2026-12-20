package com.leen.erp.masterdata;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {
    boolean existsByCode(String code);

    Optional<Warehouse> findByCode(String code);

    Optional<Warehouse> findFirstByDefaultFlagTrue();

    List<Warehouse> findAllByOrderByIdAsc();
}
