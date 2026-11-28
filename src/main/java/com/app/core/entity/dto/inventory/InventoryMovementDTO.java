package com.app.core.entity.dto.inventory;

import java.util.Date;
import java.util.UUID;

import com.app.core.entity.model.InventoryMovementType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class InventoryMovementDTO {
	private Long id;
	private Long productId;
	private Long warehouseId;
	private String warehouseCode;
	private InventoryMovementType type;
	private Integer quantityDelta;
	private String reason;
	private UUID orderId;
	private Long entryId;
	private String createdBy;
	private Date createdAt;
}
