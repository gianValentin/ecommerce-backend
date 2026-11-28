package com.app.core.entity.dto.inventory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class StockTransferDTO {

	@NotNull
	private Long productId;

	@NotNull
	private Long sourceWarehouseId;

	@NotNull
	private Long destinationWarehouseId;

	@NotNull
	@Positive
	private Integer quantity;

	@NotBlank
	@Size(max = 255)
	private String reason;
}
