package com.app.core.entity.dto.inventory;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class InventoryStockItemDTO {
	private Long productId;
	private String productCode;
	private String productName;
	private String categoryName;
	private Long warehouseId;
	private String warehouseCode;
	private String warehouseName;
	private Integer quantity;
}
