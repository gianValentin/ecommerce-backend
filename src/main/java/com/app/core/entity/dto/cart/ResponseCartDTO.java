package com.app.core.entity.dto.cart;

import java.math.BigDecimal;
import java.util.Date;
import java.util.Set;
import java.util.UUID;

import com.app.core.entity.dto.entry.ResponseEntryDTO;
import com.app.core.entity.dto.user.ResponseUserDTO;
import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@NoArgsConstructor
@AllArgsConstructor
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ResponseCartDTO {
	private UUID id;
	private BigDecimal subTotal;
	private BigDecimal discount;
	private BigDecimal total;
	private ResponseUserDTO user;
	private Set<ResponseEntryDTO> entries;
	private Date createAt;
}
