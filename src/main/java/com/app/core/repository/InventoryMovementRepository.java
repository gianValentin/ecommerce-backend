package com.app.core.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.app.core.entity.model.InventoryMovementModel;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovementModel, Long> {
	@Query("""
			select movement from InventoryMovementModel movement
			join fetch movement.productStock stock
			join fetch stock.product
			join fetch stock.warehouse
			where stock.product.id = :productId
			order by movement.createdAt desc, movement.id desc
			""")
	List<InventoryMovementModel> findByProductIdOrderByCreatedAtDesc(@Param("productId") Long productId);
}
