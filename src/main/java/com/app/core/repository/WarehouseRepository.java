package com.app.core.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.app.core.entity.model.WarehouseModel;

public interface WarehouseRepository extends JpaRepository<WarehouseModel, Long> {
	List<WarehouseModel> findAllByOrderByCodeAsc();
	List<WarehouseModel> findAllByActiveTrueOrderByCodeAsc();
	Optional<WarehouseModel> findByCode(String code);
}
