package com.app.core.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import com.app.core.entity.model.CategoryModel;
import com.app.core.entity.model.CartModel;
import com.app.core.entity.model.EntryModel;
import com.app.core.entity.model.ProductModel;
import com.app.core.entity.model.ProductStockModel;
import com.app.core.entity.model.WarehouseModel;
import com.app.core.entity.dto.inventory.InventoryStockItemDTO;
import com.app.core.repository.ProductRepository;
import com.app.core.service.impl.DefaultInventoryService;

@DataJpaTest
@Transactional
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class InventoryRepositoryTest {

	@Autowired
	private ProductStockRepository productStockRepository;

	@Autowired
	private ProductRepository productRepository;

	@Autowired
	private WarehouseRepository warehouseRepository;

	@Autowired
	private InventoryMovementRepository inventoryMovementRepository;

	@Autowired
	private TestEntityManager entityManager;

	@Test
	void inventoryBalancesAreScopedToProductAndWarehouseAndSummedForCatalog() {
		CategoryModel category = entityManager.persist(CategoryModel.builder().name("Inventory test category").build());
		ProductModel product = entityManager.persist(ProductModel.builder()
				.code("STK01")
				.name("Stock test product")
				.category(category)
				.build());
		WarehouseModel north = warehouseRepository.save(WarehouseModel.builder()
				.code("TEST-NORTH").name("Test North").active(true).build());
		WarehouseModel south = warehouseRepository.save(WarehouseModel.builder()
				.code("TEST-SOUTH").name("Test South").active(true).build());
		productStockRepository.save(ProductStockModel.builder()
				.product(product).warehouse(north).quantity(4).build());
		productStockRepository.save(ProductStockModel.builder()
				.product(product).warehouse(south).quantity(7).build());
		entityManager.flush();
		entityManager.clear();

		assertThat(productStockRepository.sumQuantityByProductId(product.getId())).isEqualTo(11L);
		assertThat(productStockRepository.sumQuantitiesByProductIds(java.util.List.of(product.getId())))
				.singleElement()
				.satisfies(summary -> {
					assertThat(summary.getProductId()).isEqualTo(product.getId());
					assertThat(summary.getQuantity()).isEqualTo(11L);
				});
		assertThat(productStockRepository.findByProductIdOrderByWarehouseIdForUpdate(product.getId()))
				.extracting(ProductStockModel::getQuantity)
				.containsExactly(4, 7);
		assertThat(productStockRepository.findByProductIdOrderByWarehouseCodeAsc(product.getId()))
				.extracting(stock -> stock.getWarehouse().getCode())
				.containsExactly("TEST-NORTH", "TEST-SOUTH");
		assertThat(inventoryMovementRepository.count()).isZero();
	}

	@Test
	void checkoutDeductsAcrossWarehousesAndWritesSaleMovements() {
		CategoryModel category = entityManager.persist(CategoryModel.builder().name("Checkout inventory category").build());
		ProductModel product = entityManager.persist(ProductModel.builder()
				.code("STK02")
				.name("Checkout stock product")
				.category(category)
				.build());
		WarehouseModel north = warehouseRepository.save(WarehouseModel.builder()
				.code("SALE-NORTH").name("Sale North").active(true).build());
		WarehouseModel south = warehouseRepository.save(WarehouseModel.builder()
				.code("SALE-SOUTH").name("Sale South").active(true).build());
		productStockRepository.save(ProductStockModel.builder().product(product).warehouse(north).quantity(2).build());
		productStockRepository.save(ProductStockModel.builder().product(product).warehouse(south).quantity(4).build());
		EntryModel entry = entityManager.persist(EntryModel.builder().product(product).amount(5).build());
		CartModel order = CartModel.builder()
				.id(java.util.UUID.randomUUID())
				.entries(new java.util.HashSet<>(java.util.List.of(entry)))
				.build();
		entityManager.flush();

		new DefaultInventoryService(
				productRepository, warehouseRepository, productStockRepository, inventoryMovementRepository)
				.deductForOrder(order);
		entityManager.flush();
		entityManager.clear();

		assertThat(productStockRepository.sumQuantityByProductId(product.getId())).isEqualTo(1L);
		assertThat(inventoryMovementRepository.findByProductIdOrderByCreatedAtDesc(product.getId()))
				.hasSize(2)
				.extracting(movement -> movement.getQuantityDelta())
				.containsExactlyInAnyOrder(-2, -3);
	}

	@Test
	void paginatedStockListIncludesEveryActiveProductWarehousePairAndZeroBalances() {
		CategoryModel category = entityManager.persist(CategoryModel.builder().name("Paged stock category").build());
		ProductModel firstProduct = entityManager.persist(ProductModel.builder()
				.code("PAGE01").name("ListingMarker headphones").category(category).build());
		ProductModel secondProduct = entityManager.persist(ProductModel.builder()
				.code("PAGE02").name("ListingMarker speaker").category(category).build());
		WarehouseModel warehouse = warehouseRepository.save(WarehouseModel.builder()
				.code("PAGE-WH").name("Paged warehouse").active(true).build());
		productStockRepository.save(ProductStockModel.builder()
				.product(firstProduct).warehouse(warehouse).quantity(9).build());
		entityManager.flush();
		entityManager.clear();

		Page<InventoryStockItemDTO> page = productStockRepository.findInventoryBalances(
				warehouse.getId(), "listingmarker", PageRequest.of(0, 1));

		assertThat(page.getTotalElements()).isEqualTo(2);
		assertThat(page.getTotalPages()).isEqualTo(2);
		assertThat(page.getContent()).hasSize(1);
		assertThat(page.getContent().get(0).getWarehouseId()).isEqualTo(warehouse.getId());
		assertThat(page.getContent().get(0).getProductName().toLowerCase()).contains("listingmarker");

		Page<InventoryStockItemDTO> allWarehouseRows = productStockRepository.findInventoryBalances(
				null, "listingmarker", PageRequest.of(0, 20));
		assertThat(allWarehouseRows.getTotalElements()).isEqualTo(2L * warehouseRepository.findAllByActiveTrueOrderByCodeAsc().size());
		assertThat(allWarehouseRows.getContent())
				.anySatisfy(row -> {
					assertThat(row.getProductId()).isEqualTo(secondProduct.getId());
					assertThat(row.getQuantity()).isZero();
				});
	}
}
