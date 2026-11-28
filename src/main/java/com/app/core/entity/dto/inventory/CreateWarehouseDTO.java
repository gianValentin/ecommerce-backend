package com.app.core.entity.dto.inventory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateWarehouseDTO {

	@NotBlank
	@Size(max = 40)
	private String code;

	@NotBlank
	@Size(max = 120)
	private String name;
}
