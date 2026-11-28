package com.app.core.service;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.app.core.entity.model.CartModel;
import com.app.core.entity.model.ProductStockModel;
import com.app.core.entity.model.WarehouseModel;
import com.app.core.entity.model.InventoryMovementModel;
import com.app.core.entity.dto.inventory.InventoryStockItemDTO;

public interface InventoryService {
	List<WarehouseModel> getWarehouses();
	WarehouseModel createWarehouse(String code, String name);
	List<ProductStockModel> getStockForProduct(Long productId);
	Page<InventoryStockItemDTO> getStockList(Long warehouseId, String search, Pageable pageable);
	ProductStockModel adjustStock(Long productId, Long warehouseId, int quantityDelta, String reason, String actor);
	void transferStock(Long productId, Long sourceWarehouseId, Long destinationWarehouseId,
			int quantity, String reason, String actor);
	List<InventoryMovementModel> getMovementsForProduct(Long productId);
	void deductForOrder(CartModel order);
}
