package com.app.core.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.app.core.config.ValidationConfig;
import com.app.core.entity.dto.inventory.InventoryStockItemDTO;
import com.app.core.entity.model.ProductModel;
import com.app.core.entity.model.ProductStockModel;
import com.app.core.entity.model.WarehouseModel;
import com.app.core.security.JwtAuthenticationFilter;
import com.app.core.service.InventoryService;
import com.fasterxml.jackson.databind.ObjectMapper;

@WebMvcTest(
		controllers = InventoryController.class,
		excludeFilters = @ComponentScan.Filter(
				type = FilterType.ASSIGNABLE_TYPE,
				classes = JwtAuthenticationFilter.class))
@Import(ValidationConfig.class)
class InventoryControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockBean
	private InventoryService inventoryService;

	private final ObjectMapper objectMapper = new ObjectMapper();

	@Test
	@WithMockUser(roles = "ADMIN")
	void adminCanListWarehouses() throws Exception {
		Mockito.when(inventoryService.getWarehouses())
				.thenReturn(List.of(WarehouseModel.builder().id(1L).code("MAIN").name("Main").active(true).build()));

		mockMvc.perform(get("/api/v1/inventory/warehouses"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].code").value("MAIN"));
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void adminCanGetPaginatedProductStockAcrossWarehouses() throws Exception {
		InventoryStockItemDTO item = new InventoryStockItemDTO(
				3L, "SKU03", "Auriculares Pulse", "Audio", 2L, "MAIN", "Principal", 12);
		Page<InventoryStockItemDTO> result = new PageImpl<>(
				List.of(item), PageRequest.of(0, 2), 5);
		Mockito.when(inventoryService.getStockList(null, "pulse", PageRequest.of(0, 2)))
				.thenReturn(result);

		mockMvc.perform(get("/api/v1/inventory/stock")
						.param("search", "pulse")
						.param("page", "0")
						.param("size", "2"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].productId").value(3))
				.andExpect(jsonPath("$.content[0].productCode").value("SKU03"))
				.andExpect(jsonPath("$.content[0].warehouseCode").value("MAIN"))
				.andExpect(jsonPath("$.content[0].quantity").value(12))
				.andExpect(jsonPath("$.totalElements").value(5))
				.andExpect(jsonPath("$.totalPages").value(3));
	}

	@Test
	@WithMockUser(username = "admin", roles = "ADMIN")
	void adminCanAdjustProductStock() throws Exception {
		WarehouseModel warehouse = WarehouseModel.builder().id(2L).code("NORTH").name("North").active(true).build();
		ProductModel product = ProductModel.builder().id(3L).code("SKU03").build();
		ProductStockModel stock = ProductStockModel.builder()
				.product(product).warehouse(warehouse).quantity(8).build();
		Mockito.when(inventoryService.adjustStock(3L, 2L, 5, "Received shipment", "admin"))
				.thenReturn(stock);

		mockMvc.perform(post("/api/v1/inventory/adjustments").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(new AdjustmentRequest(3L, 2L, 5, "Received shipment"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.productId").value(3))
				.andExpect(jsonPath("$.warehouseId").value(2))
				.andExpect(jsonPath("$.quantity").value(8));
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void adjustmentRequiresReason() throws Exception {
		mockMvc.perform(post("/api/v1/inventory/adjustments").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"productId\":3,\"warehouseId\":2,\"quantityDelta\":5,\"reason\":\" \"}"))
				.andExpect(status().isBadRequest());

		Mockito.verify(inventoryService, Mockito.never()).adjustStock(any(), any(), any(Integer.class), any(), any());
	}

	@Test
	@WithMockUser(username = "admin", roles = "ADMIN")
	void adminCanTransferStockBetweenWarehouses() throws Exception {
		mockMvc.perform(post("/api/v1/inventory/transfers").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"productId\":3,\"sourceWarehouseId\":2,\"destinationWarehouseId\":4,"
								+ "\"quantity\":2,\"reason\":\"Rebalance\"}"))
				.andExpect(status().isNoContent());

		Mockito.verify(inventoryService).transferStock(3L, 2L, 4L, 2, "Rebalance", "admin");
	}

	private record AdjustmentRequest(Long productId, Long warehouseId, Integer quantityDelta, String reason) {
	}
}
