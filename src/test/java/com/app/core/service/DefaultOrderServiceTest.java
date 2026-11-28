package com.app.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.app.core.entity.dto.cart.ResponseCartDTO;
import com.app.core.entity.model.CartModel;
import com.app.core.entity.model.CType;
import com.app.core.entity.model.EntryModel;
import com.app.core.entity.model.UserModel;
import com.app.core.exception.CECartException;
import com.app.core.repository.CartRepository;
import com.app.core.security.entity.Role;
import com.app.core.service.impl.DefaultOrderService;
import com.app.core.service.InventoryService;

@SpringBootTest
public class DefaultOrderServiceTest {

	@Autowired
	private OrderService orderService;

	@MockBean
	private CartRepository cartRepository;

	@MockBean
	private UserService userService;

	@MockBean
	private ModelMapper modelMapper;

	@MockBean
	private NotificationService notificationService;

	@MockBean
	private InventoryService inventoryService;

	private UserModel userSession;
	private CartModel cartWithEntries;

	@BeforeEach
	void setUp() {
		userSession = UserModel.builder()
				.id(UUID.randomUUID())
				.username("testuser")
				.build();

		cartWithEntries = CartModel.builder()
				.id(UUID.randomUUID())
				.user(userSession)
				.build();
		cartWithEntries.addEntry(EntryModel.builder()
				.id(1L)
				.product(com.app.core.entity.model.ProductModel.builder().id(1L).build())
				.amount(1)
				.build());
	}

	@Test
	@DisplayName("PlaceOrder case anonymous session should throw exception")
	public void placeOrderCaseAnonymousSessionShouldThrowException() {
		Mockito.when(userService.isAnonymousSession()).thenReturn(true);

		assertThrows(CECartException.class, () -> orderService.placeOrder());
		Mockito.verify(notificationService, Mockito.never()).notifyOrderGenerated(any());
	}

	@Test
	@DisplayName("PlaceOrder case cart not found should throw exception")
	public void placeOrderCaseCartNotFoundShouldThrowException() {
		Mockito.when(userService.isAnonymousSession()).thenReturn(false);
		Mockito.when(userService.getSessionUser()).thenReturn(userSession);
		Mockito.when(cartRepository.findCartAvailableByUser(userSession.getId(), CType.CART))
				.thenReturn(List.of());

		assertThrows(CECartException.class, () -> orderService.placeOrder());
		Mockito.verify(notificationService, Mockito.never()).notifyOrderGenerated(any());
	}

	@Test
	@DisplayName("PlaceOrder case empty cart should throw exception")
	public void placeOrderCaseEmptyCartShouldThrowException() {
		CartModel emptyCart = CartModel.builder()
				.id(UUID.randomUUID())
				.user(userSession)
				.build();

		Mockito.when(userService.isAnonymousSession()).thenReturn(false);
		Mockito.when(userService.getSessionUser()).thenReturn(userSession);
		Mockito.when(cartRepository.findCartAvailableByUser(userSession.getId(), CType.CART))
				.thenReturn(List.of(emptyCart));

		assertThrows(CECartException.class, () -> orderService.placeOrder());
		Mockito.verify(notificationService, Mockito.never()).notifyOrderGenerated(any());
	}

	@Test
	@DisplayName("PlaceOrder case success should generate order and send WebSocket notification")
	public void placeOrderCaseSuccessShouldGenerateOrderAndSendNotification() {
		CartModel savedOrder = CartModel.builder()
				.id(cartWithEntries.getId())
				.user(userSession)
				.build();

		Mockito.when(userService.isAnonymousSession()).thenReturn(false);
		Mockito.when(userService.getSessionUser()).thenReturn(userSession);
		Mockito.when(cartRepository.findCartAvailableByUser(userSession.getId(), CType.CART))
				.thenReturn(List.of(cartWithEntries));
		Mockito.when(cartRepository.save(any(CartModel.class))).thenReturn(savedOrder);

		CartModel result = orderService.placeOrder();

		assertNotNull(result);
		Mockito.verify(cartRepository).save(cartWithEntries);
		Mockito.verify(inventoryService).deductForOrder(savedOrder);
		Mockito.verify(notificationService).notifyOrderGenerated(savedOrder);
	}

	@Test
	@DisplayName("Get pageable orders across users without reading the session user")
	public void getPageableOrdersCaseSuccess() {
		Pageable pageable = PageRequest.of(0, 5);
		CartModel order = CartModel.builder()
				.id(UUID.randomUUID())
				.user(userSession)
				.type(CType.ORDER)
				.build();
		ResponseCartDTO response = new ResponseCartDTO();
		Mockito.when(cartRepository.findCartsByCTypeAndUserRole(CType.ORDER, Role.USER, pageable))
				.thenReturn(new PageImpl<>(List.of(order), pageable, 1));
		Mockito.when(modelMapper.map(order, ResponseCartDTO.class)).thenReturn(response);

		Page<ResponseCartDTO> result = orderService.getAll(pageable);

		assertThat(result.getContent()).containsExactly(response);
		assertThat(result.getTotalElements()).isEqualTo(1);
		Mockito.verify(cartRepository).findCartsByCTypeAndUserRole(CType.ORDER, Role.USER, pageable);
		Mockito.verify(userService, never()).getSessionUser();
	}

	@Test
	@DisplayName("Get all orders across users without reading the session user")
	public void getAllOrdersCaseSuccess() {
		CartModel order = CartModel.builder()
				.id(UUID.randomUUID())
				.user(userSession)
				.type(CType.ORDER)
				.build();
		ResponseCartDTO response = new ResponseCartDTO();
		Mockito.when(cartRepository.findCartsByCTypeAndUserRole(CType.ORDER, Role.USER))
				.thenReturn(List.of(order));
		Mockito.when(modelMapper.map(order, ResponseCartDTO.class)).thenReturn(response);

		List<ResponseCartDTO> result = orderService.getAll();

		assertThat(result).containsExactly(response);
		Mockito.verify(cartRepository).findCartsByCTypeAndUserRole(CType.ORDER, Role.USER);
		Mockito.verify(userService, never()).getSessionUser();
	}

	@Test
	@DisplayName("Get session orders pageable filters by session user, ORDER type, and USER role")
	public void getSessionOrdersPageableCaseSuccess() {
		Pageable pageable = PageRequest.of(1, 3);
		CartModel sessionOrder = CartModel.builder()
				.id(UUID.randomUUID())
				.user(userSession)
				.type(CType.ORDER)
				.build();
		ResponseCartDTO response = new ResponseCartDTO();
		Mockito.when(userService.getSessionUser()).thenReturn(userSession);
		Mockito.when(cartRepository.findCartsByUserAndCTypeAndUserRole(
				userSession.getId(), CType.ORDER, Role.USER, pageable))
				.thenReturn(new PageImpl<>(List.of(sessionOrder), pageable, 4));
		Mockito.when(modelMapper.map(sessionOrder, ResponseCartDTO.class)).thenReturn(response);

		Page<ResponseCartDTO> result = orderService.getSessionOrders(pageable);

		assertThat(result.getContent()).containsExactly(response);
		assertThat(result.getTotalElements()).isEqualTo(4);
		Mockito.verify(cartRepository).findCartsByUserAndCTypeAndUserRole(
				userSession.getId(), CType.ORDER, Role.USER, pageable);
		Mockito.verify(userService).getSessionUser();
	}

	@Test
	@DisplayName("Get session orders list filters by session user, ORDER type, and USER role")
	public void getSessionOrdersListCaseSuccess() {
		CartModel sessionOrder = CartModel.builder()
				.id(UUID.randomUUID())
				.user(userSession)
				.type(CType.ORDER)
				.build();
		ResponseCartDTO response = new ResponseCartDTO();
		Mockito.when(userService.getSessionUser()).thenReturn(userSession);
		Mockito.when(cartRepository.findCartsByUserAndCTypeAndUserRole(
				userSession.getId(), CType.ORDER, Role.USER))
				.thenReturn(List.of(sessionOrder));
		Mockito.when(modelMapper.map(sessionOrder, ResponseCartDTO.class)).thenReturn(response);

		List<ResponseCartDTO> result = orderService.getSessionOrders();

		assertThat(result).containsExactly(response);
		Mockito.verify(cartRepository).findCartsByUserAndCTypeAndUserRole(
				userSession.getId(), CType.ORDER, Role.USER);
		Mockito.verify(userService).getSessionUser();
	}

	@Test
	@DisplayName("Get order by id filters by session user, ORDER type, and USER role")
	public void getSessionOrderByIdCaseSuccess() {
		UUID orderId = UUID.randomUUID();
		CartModel sessionOrder = CartModel.builder()
				.id(orderId)
				.user(userSession)
				.type(CType.ORDER)
				.build();
		ResponseCartDTO response = new ResponseCartDTO();
		Mockito.when(userService.getSessionUser()).thenReturn(userSession);
		Mockito.when(cartRepository.findByCartIdAndUserIdAndCTypeAndUserRole(
				orderId, userSession.getId(), CType.ORDER, Role.USER))
				.thenReturn(List.of(sessionOrder));
		Mockito.when(modelMapper.map(sessionOrder, ResponseCartDTO.class)).thenReturn(response);

		ResponseCartDTO result = orderService.getSessionOrderById(orderId.toString());

		assertThat(result).isSameAs(response);
		Mockito.verify(cartRepository).findByCartIdAndUserIdAndCTypeAndUserRole(
				orderId, userSession.getId(), CType.ORDER, Role.USER);
		Mockito.verify(userService).getSessionUser();
	}

	@Configuration
	@Import(DefaultOrderService.class)
	static class TestConfig {
		@Bean
		CartRepository cartRepository() { return mock(CartRepository.class); }
		@Bean
		UserService userService() { return mock(UserService.class); }
		@Bean
		ModelMapper modelMapper() { return mock(ModelMapper.class); }
		@Bean
		NotificationService notificationService() { return mock(NotificationService.class); }
	}
}
