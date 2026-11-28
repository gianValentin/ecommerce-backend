package com.app.core.repository;

import java.util.List;
import java.util.Optional;
import java.util.Collection;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.app.core.entity.dto.inventory.InventoryStockItemDTO;
import com.app.core.entity.model.ProductStockModel;

public interface ProductStockRepository extends JpaRepository<ProductStockModel, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select stock from ProductStockModel stock
			where stock.product.id = :productId and stock.warehouse.active = true
			order by stock.warehouse.id
			""")
	List<ProductStockModel> findByProductIdOrderByWarehouseIdForUpdate(@Param("productId") Long productId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select stock from ProductStockModel stock
			where stock.product.id = :productId and stock.warehouse.id = :warehouseId
			""")
	Optional<ProductStockModel> findByProductIdAndWarehouseIdForUpdate(
			@Param("productId") Long productId, @Param("warehouseId") Long warehouseId);

	@Query("""
			select coalesce(sum(stock.quantity), 0) from ProductStockModel stock
			where stock.product.id = :productId and stock.warehouse.active = true
			""")
	Long sumQuantityByProductId(@Param("productId") Long productId);

	@Query("""
			select stock.product.id as productId, coalesce(sum(stock.quantity), 0) as quantity
			from ProductStockModel stock
			where stock.product.id in :productIds and stock.warehouse.active = true
			group by stock.product.id
			""")
	List<ProductStockSummary> sumQuantitiesByProductIds(@Param("productIds") Collection<Long> productIds);

	@Query("""
			select stock from ProductStockModel stock
			join fetch stock.product
			join fetch stock.warehouse
			where stock.product.id = :productId
			order by stock.warehouse.code
			""")
	List<ProductStockModel> findByProductIdOrderByWarehouseCodeAsc(@Param("productId") Long productId);

	@Query(value = """
			select new com.app.core.entity.dto.inventory.InventoryStockItemDTO(
				product.id, product.code, product.name, category.name,
				warehouse.id, warehouse.code, warehouse.name,
				coalesce((select stock.quantity from ProductStockModel stock
					where stock.product = product and stock.warehouse = warehouse), 0))
			from ProductModel product
			join product.category category,
			WarehouseModel warehouse
			where warehouse.active = true
				and (:warehouseId is null or warehouse.id = :warehouseId)
				and (:search = ''
					or lower(product.name) like lower(concat('%', :search, '%'))
					or lower(product.code) like lower(concat('%', :search, '%')))
			order by product.name asc, warehouse.code asc
			""",
			countQuery = """
			select count(product.id)
			from ProductModel product,
			WarehouseModel warehouse
			where warehouse.active = true
				and (:warehouseId is null or warehouse.id = :warehouseId)
				and (:search = ''
					or lower(product.name) like lower(concat('%', :search, '%'))
					or lower(product.code) like lower(concat('%', :search, '%')))
			""")
	Page<InventoryStockItemDTO> findInventoryBalances(
			@Param("warehouseId") Long warehouseId,
			@Param("search") String search,
			Pageable pageable);

	interface ProductStockSummary {
		Long getProductId();
		Long getQuantity();
	}
}
