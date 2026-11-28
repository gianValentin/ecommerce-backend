package com.app.core.entity.dto.inventory;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductStockDTO {
	private Long productId;
	private Long warehouseId;
	private String warehouseCode;
	private String warehouseName;
	private Integer quantity;
}
