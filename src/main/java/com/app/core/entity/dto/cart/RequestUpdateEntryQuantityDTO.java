package com.app.core.entity.dto.cart;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@NoArgsConstructor
@AllArgsConstructor
@Data
public class RequestUpdateEntryQuantityDTO {
	@NotNull
	@Min(value = 1, message = "amount must be at least 1")
	private Integer amount;
}
