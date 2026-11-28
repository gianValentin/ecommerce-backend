package com.app.core.entity.dto.inventory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class StockAdjustmentDTO {

	@NotNull
	private Long productId;

	@NotNull
	private Long warehouseId;

	@NotNull
	private Integer quantityDelta;

	@NotBlank
	@Size(max = 255)
	private String reason;
}
