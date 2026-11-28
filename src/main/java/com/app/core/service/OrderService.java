package com.app.core.service;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.app.core.entity.dto.cart.ResponseCartDTO;
import com.app.core.entity.model.CartModel;

public interface OrderService {
	Page<ResponseCartDTO> getAll(Pageable pageable);
	List<ResponseCartDTO> getAll();
	Page<ResponseCartDTO> getSessionOrders(Pageable pageable);
	List<ResponseCartDTO> getSessionOrders();
	ResponseCartDTO getSessionOrderById(String id);
	ResponseCartDTO getById(String id);
	CartModel placeOrder();
}
