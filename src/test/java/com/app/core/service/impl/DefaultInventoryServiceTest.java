package com.app.core.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.app.core.entity.model.CartModel;
import com.app.core.entity.model.EntryModel;
import com.app.core.entity.model.InventoryMovementModel;
import com.app.core.entity.dto.inventory.InventoryStockItemDTO;
import com.app.core.entity.model.ProductModel;
import com.app.core.entity.model.ProductStockModel;
import com.app.core.entity.model.WarehouseModel;
import com.app.core.exception.InsufficientStockException;
import com.app.core.repository.InventoryMovementRepository;
import com.app.core.repository.ProductRepository;
import com.app.core.repository.ProductStockRepository;
import com.app.core.repository.WarehouseRepository;

@ExtendWith(MockitoExtension.class)
class DefaultInventoryServiceTest {

	@Mock
	private ProductRepository productRepository;

	@Mock
	private WarehouseRepository warehouseRepository;

	@Mock
	private ProductStockRepository productStockRepository;

	@Mock
	private InventoryMovementRepository inventoryMovementRepository;

	@InjectMocks
	private DefaultInventoryService inventoryService;

	@Test
	void adjustmentChangesWarehouseBalanceAndCreatesAuditMovement() {
		ProductModel product = product(10L);
		WarehouseModel warehouse = warehouse(20L);
		ProductStockModel stock = ProductStockModel.builder()
				.id(30L)
				.product(product)
				.warehouse(warehouse)
				.quantity(4)
				.build();
		when(productRepository.findById(10L)).thenReturn(Optional.of(product));
		when(warehouseRepository.findById(20L)).thenReturn(Optional.of(warehouse));
		when(productStockRepository.findByProductIdAndWarehouseIdForUpdate(10L, 20L))
				.thenReturn(Optional.of(stock));
		when(productStockRepository.save(stock)).thenReturn(stock);

		ProductStockModel updated = inventoryService.adjustStock(10L, 20L, 3, "Recepción inicial", "admin");

		assertThat(updated.getQuantity()).isEqualTo(7);
		verify(productStockRepository).save(stock);
		verify(inventoryMovementRepository).save(any(InventoryMovementModel.class));
	}

	@Test
	void stockListNormalizesSearchAndDelegatesPagination() {
		PageRequest pageable = PageRequest.of(1, 2);
		InventoryStockItemDTO row = new InventoryStockItemDTO(
				10L, "SKU10", "Product 10", "Category", 20L, "WH-20", "Warehouse 20", 6);
		when(productStockRepository.findInventoryBalances(null, "pulse", pageable))
				.thenReturn(new PageImpl<>(List.of(row), pageable, 3));

		Page<InventoryStockItemDTO> result = inventoryService.getStockList(null, "  Pulse  ", pageable);

		assertThat(result.getContent()).containsExactly(row);
		assertThat(result.getTotalElements()).isEqualTo(3);
		verify(productStockRepository).findInventoryBalances(null, "pulse", pageable);
	}

	@Test
	void stockListUsesEmptySearchSentinelWhenSearchIsOmitted() {
		PageRequest pageable = PageRequest.of(0, 10);
		when(productStockRepository.findInventoryBalances(null, "", pageable))
				.thenReturn(Page.empty(pageable));

		Page<InventoryStockItemDTO> result = inventoryService.getStockList(null, null, pageable);

		assertThat(result.getContent()).isEmpty();
		verify(productStockRepository).findInventoryBalances(null, "", pageable);
	}

	@Test
	void orderCanAllocateOneEntryAcrossWarehouses() {
		ProductModel product = product(10L);
		WarehouseModel firstWarehouse = warehouse(20L);
		WarehouseModel secondWarehouse = warehouse(21L);
		ProductStockModel firstStock = stock(30L, product, firstWarehouse, 2);
		ProductStockModel secondStock = stock(31L, product, secondWarehouse, 4);
		EntryModel entry = EntryModel.builder().id(100L).product(product).amount(5).build();
		CartModel order = CartModel.builder()
				.id(UUID.randomUUID())
				.entries(new java.util.HashSet<>(List.of(entry)))
				.build();
		when(productStockRepository.findByProductIdOrderByWarehouseIdForUpdate(10L))
				.thenReturn(List.of(firstStock, secondStock));

		inventoryService.deductForOrder(order);

		assertThat(firstStock.getQuantity()).isZero();
		assertThat(secondStock.getQuantity()).isEqualTo(1);
		verify(productStockRepository).save(firstStock);
		verify(productStockRepository).save(secondStock);
		verify(inventoryMovementRepository, org.mockito.Mockito.times(2))
				.save(any(InventoryMovementModel.class));
	}

	@Test
	void transferMovesStockAndAuditsBothWarehouses() {
		ProductModel product = product(10L);
		WarehouseModel sourceWarehouse = warehouse(20L);
		WarehouseModel destinationWarehouse = warehouse(21L);
		ProductStockModel sourceStock = stock(30L, product, sourceWarehouse, 8);
		ProductStockModel destinationStock = stock(31L, product, destinationWarehouse, 1);
		when(productRepository.findById(10L)).thenReturn(Optional.of(product));
		when(warehouseRepository.findById(20L)).thenReturn(Optional.of(sourceWarehouse));
		when(warehouseRepository.findById(21L)).thenReturn(Optional.of(destinationWarehouse));
		when(productStockRepository.findByProductIdOrderByWarehouseIdForUpdate(10L))
				.thenReturn(List.of(sourceStock, destinationStock));
		when(productStockRepository.save(any(ProductStockModel.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));

		inventoryService.transferStock(10L, 20L, 21L, 3, "Rebalance", "admin");

		assertThat(sourceStock.getQuantity()).isEqualTo(5);
		assertThat(destinationStock.getQuantity()).isEqualTo(4);
		verify(inventoryMovementRepository, org.mockito.Mockito.times(2))
				.save(any(InventoryMovementModel.class));
	}

	@Test
	void insufficientStockDoesNotPartiallyDeductAnyOrderLine() {
		ProductModel availableProduct = product(10L);
		ProductModel unavailableProduct = product(11L);
		ProductStockModel availableStock = stock(30L, availableProduct, warehouse(20L), 5);
		ProductStockModel insufficientStock = stock(31L, unavailableProduct, warehouse(21L), 1);
		CartModel order = CartModel.builder()
				.id(UUID.randomUUID())
				.entries(new java.util.HashSet<>(List.of(
						EntryModel.builder().id(100L).product(availableProduct).amount(2).build(),
						EntryModel.builder().id(101L).product(unavailableProduct).amount(3).build())))
				.build();
		when(productStockRepository.findByProductIdOrderByWarehouseIdForUpdate(10L))
				.thenReturn(List.of(availableStock));
		when(productStockRepository.findByProductIdOrderByWarehouseIdForUpdate(11L))
				.thenReturn(List.of(insufficientStock));

		assertThrows(InsufficientStockException.class, () -> inventoryService.deductForOrder(order));

		assertThat(availableStock.getQuantity()).isEqualTo(5);
		assertThat(insufficientStock.getQuantity()).isEqualTo(1);
		org.mockito.Mockito.verifyNoInteractions(inventoryMovementRepository);
	}

	private ProductModel product(Long id) {
		return ProductModel.builder().id(id).code("SKU-" + id).name("Product " + id).build();
	}

	private WarehouseModel warehouse(Long id) {
		return WarehouseModel.builder().id(id).code("WH-" + id).name("Warehouse " + id).active(true).build();
	}

	private ProductStockModel stock(Long id, ProductModel product, WarehouseModel warehouse, int quantity) {
		return ProductStockModel.builder()
				.id(id)
				.product(product)
				.warehouse(warehouse)
				.quantity(quantity)
				.build();
	}
}
