package com.app.core.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.app.core.entity.dto.inventory.CreateWarehouseDTO;
import com.app.core.entity.dto.inventory.InventoryMovementDTO;
import com.app.core.entity.dto.inventory.InventoryStockItemDTO;
import com.app.core.entity.dto.inventory.ProductStockDTO;
import com.app.core.entity.dto.inventory.StockAdjustmentDTO;
import com.app.core.entity.dto.inventory.StockTransferDTO;
import com.app.core.entity.dto.inventory.WarehouseDTO;
import com.app.core.entity.model.InventoryMovementModel;
import com.app.core.entity.model.ProductStockModel;
import com.app.core.entity.model.WarehouseModel;
import com.app.core.service.InventoryService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("api/v1/inventory")
@RequiredArgsConstructor
@Tag(name = "Inventory", description = "Warehouse stock and movement management")
public class InventoryController {

	private final InventoryService inventoryService;

	@GetMapping("/warehouses")
	@Operation(summary = "List warehouses")
	public ResponseEntity<List<WarehouseDTO>> getWarehouses() {
		return ResponseEntity.ok(inventoryService.getWarehouses().stream().map(this::toWarehouseDTO).toList());
	}

	@PostMapping("/warehouses")
	@Operation(summary = "Create a warehouse")
	public ResponseEntity<WarehouseDTO> createWarehouse(@Valid @RequestBody CreateWarehouseDTO request) {
		WarehouseModel warehouse = inventoryService.createWarehouse(request.getCode(), request.getName());
		return ResponseEntity.status(HttpStatus.CREATED).body(toWarehouseDTO(warehouse));
	}

	@GetMapping("/products/{productId}/stock")
	@Operation(summary = "Get a product's balance in each warehouse")
	public ResponseEntity<List<ProductStockDTO>> getProductStock(@PathVariable Long productId) {
		return ResponseEntity.ok(inventoryService.getStockForProduct(productId).stream().map(this::toStockDTO).toList());
	}

	@GetMapping("/stock")
	@Operation(summary = "Get paginated product stock balances across active warehouses")
	public ResponseEntity<Page<InventoryStockItemDTO>> getStockList(
			@RequestParam(required = false) Long warehouseId,
			@RequestParam(required = false) String search,
			@PageableDefault(size = 20) Pageable pageable) {
		return ResponseEntity.ok(inventoryService.getStockList(warehouseId, search, pageable));
	}

	@GetMapping("/products/{productId}/movements")
	@Operation(summary = "Get a product's stock movement history")
	public ResponseEntity<List<InventoryMovementDTO>> getProductMovements(@PathVariable Long productId) {
		return ResponseEntity.ok(inventoryService.getMovementsForProduct(productId).stream()
				.map(this::toMovementDTO).toList());
	}

	@PostMapping("/adjustments")
	@Operation(summary = "Adjust stock for a product in a warehouse")
	public ResponseEntity<ProductStockDTO> adjustStock(
			@Valid @RequestBody StockAdjustmentDTO request, Authentication authentication) {
		String actor = authentication == null ? null : authentication.getName();
		ProductStockModel stock = inventoryService.adjustStock(
				request.getProductId(),
				request.getWarehouseId(),
				request.getQuantityDelta(),
				request.getReason(),
				actor);
		return ResponseEntity.ok(toStockDTO(stock));
	}

	@PostMapping("/transfers")
	@Operation(summary = "Transfer product stock between warehouses")
	public ResponseEntity<Void> transferStock(
			@Valid @RequestBody StockTransferDTO request, Authentication authentication) {
		String actor = authentication == null ? null : authentication.getName();
		inventoryService.transferStock(
				request.getProductId(),
				request.getSourceWarehouseId(),
				request.getDestinationWarehouseId(),
				request.getQuantity(),
				request.getReason(),
				actor);
		return ResponseEntity.noContent().build();
	}

	private WarehouseDTO toWarehouseDTO(WarehouseModel warehouse) {
		return new WarehouseDTO(warehouse.getId(), warehouse.getCode(), warehouse.getName(), warehouse.isActive());
	}

	private ProductStockDTO toStockDTO(ProductStockModel stock) {
		return new ProductStockDTO(
				stock.getProduct().getId(),
				stock.getWarehouse().getId(),
				stock.getWarehouse().getCode(),
				stock.getWarehouse().getName(),
				stock.getQuantity());
	}

	private InventoryMovementDTO toMovementDTO(InventoryMovementModel movement) {
		ProductStockModel stock = movement.getProductStock();
		return new InventoryMovementDTO(
				movement.getId(),
				stock.getProduct().getId(),
				stock.getWarehouse().getId(),
				stock.getWarehouse().getCode(),
				movement.getType(),
				movement.getQuantityDelta(),
				movement.getReason(),
				movement.getOrderId(),
				movement.getEntryId(),
				movement.getCreatedBy(),
				movement.getCreatedAt());
	}
}
