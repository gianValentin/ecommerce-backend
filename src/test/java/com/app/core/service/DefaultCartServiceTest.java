package com.app.core.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.app.core.entity.model.CType;
import com.app.core.entity.model.CartModel;
import com.app.core.entity.model.EntryModel;
import com.app.core.entity.model.PriceModel;
import com.app.core.entity.model.ProductModel;
import com.app.core.entity.model.UserModel;
import com.app.core.exception.CECartException;
import com.app.core.exception.CJNotFoundException;
import com.app.core.exception.InsufficientStockException;
import com.app.core.repository.CartRepository;
import com.app.core.security.entity.Role;
import com.app.core.service.impl.DefaultCartService;

public class DefaultCartServiceTest {

	private static final UUID CART_ID = UUID.randomUUID();
	private static final UUID USER_ID = UUID.randomUUID();

	private CartRepository cartRepository;
	private UserService userService;
	private ProductService productService;
	private DefaultCartService cartService;

	private UserModel registeredUser;

	@BeforeEach
	void setUp() {
		cartRepository = mock(CartRepository.class);
		userService = mock(UserService.class);
		productService = mock(ProductService.class);
		cartService = new DefaultCartService(cartRepository, userService, productService);

		registeredUser = UserModel.builder().id(USER_ID).username("gianValentin").role(Role.USER).build();
	}

	@Test
	@DisplayName("Get cart case registered user without an existing cart should create a new one")
	public void getCartCaseRegisteredUserWithoutExistingCartShouldCreateNewOne() {
		CartModel newCart = CartModel.builder().id(CART_ID).user(registeredUser).build();

		Mockito.when(userService.isAnonymousSession()).thenReturn(false);
		Mockito.when(userService.getSessionUser()).thenReturn(registeredUser);
		Mockito.when(cartRepository.findCartAvailableByUser(USER_ID, CType.CART)).thenReturn(List.of());
		Mockito.when(cartRepository.findCartByIdAndUserRole(isNull(), eq(CType.CART), eq(Role.ANONYMOUS))).thenReturn(List.of());
		Mockito.when(cartRepository.save(any(CartModel.class))).thenReturn(newCart);

		CartModel result = cartService.getCart();

		assertNotNull(result);
		verify(cartRepository).save(any(CartModel.class));
	}

	@Test
	@DisplayName("Get cart case registered user with an existing cart should reuse it")
	public void getCartCaseRegisteredUserWithExistingCartShouldReuseIt() {
		CartModel existingCart = CartModel.builder().id(CART_ID).user(registeredUser).build();

		Mockito.when(userService.isAnonymousSession()).thenReturn(false);
		Mockito.when(userService.getSessionUser()).thenReturn(registeredUser);
		Mockito.when(cartRepository.findCartAvailableByUser(USER_ID, CType.CART)).thenReturn(List.of(existingCart));
		Mockito.when(cartRepository.findCartByIdAndUserRole(isNull(), eq(CType.CART), eq(Role.ANONYMOUS))).thenReturn(List.of());

		CartModel result = cartService.getCart();

		assertEquals(CART_ID, result.getId());
		verify(cartRepository, never()).save(any(CartModel.class));
	}

	@Test
	@DisplayName("Get cart case registered user merges anonymous cart with session cart")
	public void getCartCaseRegisteredUserMergesAnonymousCartWithSessionCart() {
		String anonymousCartId = UUID.randomUUID().toString();
		CartModel sessionCart = CartModel.builder().id(CART_ID).user(registeredUser).build();
		UserModel anonymousUser = UserModel.builder().id(UUID.randomUUID()).role(Role.ANONYMOUS).build();
		CartModel anonymousCart = CartModel.builder().id(UUID.fromString(anonymousCartId)).user(anonymousUser).build();
		anonymousCart.addEntry(EntryModel.builder().id(1L).build());

		Mockito.when(userService.isAnonymousSession()).thenReturn(false);
		Mockito.when(userService.getSessionUser()).thenReturn(registeredUser);
		Mockito.when(cartRepository.findCartAvailableByUser(USER_ID, CType.CART)).thenReturn(List.of(sessionCart));
		Mockito.when(cartRepository.findCartByIdAndUserRole(UUID.fromString(anonymousCartId), CType.CART, Role.ANONYMOUS))
				.thenReturn(List.of(anonymousCart));
		Mockito.when(cartRepository.save(sessionCart)).thenReturn(sessionCart);

		CartModel result = cartService.getCart(anonymousCartId);

		assertEquals(1, result.getEntries().size());
		verify(cartRepository).delete(anonymousCart);
		verify(cartRepository).save(sessionCart);
	}

	@Test
	@DisplayName("Get cart case anonymous user with matching cart should return it")
	public void getCartCaseAnonymousUserWithMatchingCartShouldReturnIt() {
		String anonymousCartId = UUID.randomUUID().toString();
		UserModel anonymousUser = UserModel.builder().id(UUID.randomUUID()).role(Role.ANONYMOUS).build();
		CartModel anonymousCart = CartModel.builder().id(UUID.fromString(anonymousCartId)).user(anonymousUser).build();

		Mockito.when(userService.isAnonymousSession()).thenReturn(true);
		Mockito.when(cartRepository.findCartByIdAndUserRole(UUID.fromString(anonymousCartId), CType.CART, Role.ANONYMOUS))
				.thenReturn(List.of(anonymousCart));

		CartModel result = cartService.getCart(anonymousCartId);

		assertEquals(anonymousCart.getId(), result.getId());
		verify(cartRepository, never()).save(any(CartModel.class));
	}

	@Test
	@DisplayName("Get cart case anonymous user without an existing cart should create a new one")
	public void getCartCaseAnonymousUserWithoutExistingCartShouldCreateNewOne() {
		UserModel anonymousUser = UserModel.builder().id(UUID.randomUUID()).role(Role.ANONYMOUS).build();
		CartModel newAnonymousCart = CartModel.builder().id(CART_ID).user(anonymousUser).build();

		Mockito.when(userService.isAnonymousSession()).thenReturn(true);
		Mockito.when(cartRepository.findCartByIdAndUserRole(isNull(), eq(CType.CART), eq(Role.ANONYMOUS))).thenReturn(List.of());
		Mockito.when(userService.generateUserAnonymous()).thenReturn(anonymousUser);
		Mockito.when(cartRepository.save(any(CartModel.class))).thenReturn(newAnonymousCart);

		CartModel result = cartService.getCart();

		assertNotNull(result);
		verify(cartRepository).save(any(CartModel.class));
	}

	@Test
	@DisplayName("Get cart case invalid uuid format is treated as null")
	public void getCartCaseInvalidUuidFormatIsTreatedAsNull() {
		Mockito.when(userService.isAnonymousSession()).thenReturn(true);
		Mockito.when(cartRepository.findCartByIdAndUserRole(isNull(), eq(CType.CART), eq(Role.ANONYMOUS))).thenReturn(List.of());
		Mockito.when(userService.generateUserAnonymous()).thenReturn(UserModel.builder().role(Role.ANONYMOUS).build());
		Mockito.when(cartRepository.save(any(CartModel.class)))
				.thenReturn(CartModel.builder().id(CART_ID).build());

		CartModel result = cartService.getCart("not-a-valid-uuid");

		assertNotNull(result);
		verify(cartRepository).findCartByIdAndUserRole(isNull(), eq(CType.CART), eq(Role.ANONYMOUS));
	}

	@Test
	@DisplayName("Exists cart by id case invalid format returns false")
	public void existsCartByIdCaseInvalidFormatReturnsFalse() {
		assertFalse(cartService.existsCartById("not-a-valid-uuid"));
	}

	@Test
	@DisplayName("Exists cart by id case anonymous session without matching cart returns false")
	public void existsCartByIdCaseAnonymousSessionWithoutMatchingCartReturnsFalse() {
		Mockito.when(cartRepository.findCartByIdAndUserRole(CART_ID, CType.CART, Role.ANONYMOUS)).thenReturn(List.of());
		Mockito.when(userService.isAnonymousSession()).thenReturn(true);

		assertFalse(cartService.existsCartById(CART_ID.toString()));
	}

	@Test
	@DisplayName("Exists cart by id case registered session without matching anonymous cart returns true")
	public void existsCartByIdCaseRegisteredSessionWithoutMatchingAnonymousCartReturnsTrue() {
		Mockito.when(cartRepository.findCartByIdAndUserRole(CART_ID, CType.CART, Role.ANONYMOUS)).thenReturn(List.of());
		Mockito.when(userService.isAnonymousSession()).thenReturn(false);

		assertTrue(cartService.existsCartById(CART_ID.toString()));
	}

	@Test
	@DisplayName("Validate if exists cart by id case not found should throw exception")
	public void validateIfExistsCartByIdCaseNotFoundShouldThrowException() {
		assertThrows(CJNotFoundException.class, () -> cartService.validateIfExistsCartById("not-a-valid-uuid"));
	}

	@Test
	@DisplayName("Calculate cart case empty entries sets totals to zero")
	public void calculateCartCaseEmptyEntriesSetsTotalsToZero() {
		CartModel cart = CartModel.builder().build();

		cartService.calculateCart(cart);

		assertEquals(new BigDecimal("0.00"), cart.getSubTotal());
		assertEquals(new BigDecimal("0.00"), cart.getDiscount());
		assertEquals(new BigDecimal("0.00"), cart.getTotal());
	}

	@Test
	@DisplayName("Calculate cart case entries with price calculates totals")
	public void calculateCartCaseEntriesWithPriceCalculatesTotals() {
		ProductModel product = ProductModel.builder().price(PriceModel.builder().price(10.0).build()).build();
		EntryModel entry = EntryModel.builder().id(1L).amount(3).product(product).build();
		CartModel cart = CartModel.builder().build();
		cart.addEntry(entry);

		cartService.calculateCart(cart);

		assertEquals(new BigDecimal("30.00"), cart.getSubTotal());
		assertEquals(new BigDecimal("30.00"), cart.getTotal());
		assertEquals(new BigDecimal("30.00"), entry.getTotal());
	}

	@Test
	@DisplayName("Calculate cart rounds each entry to two decimals before summing")
	public void calculateCartRoundsEntriesToTwoDecimalsBeforeSumming() {
		ProductModel firstProduct = ProductModel.builder()
				.price(PriceModel.builder().price(0.105).build())
				.build();
		ProductModel secondProduct = ProductModel.builder()
				.price(PriceModel.builder().price(0.105).build())
				.build();
		EntryModel firstEntry = EntryModel.builder().id(1L).amount(1).product(firstProduct).build();
		EntryModel secondEntry = EntryModel.builder().id(2L).amount(1).product(secondProduct).build();
		CartModel cart = CartModel.builder().build();
		cart.addEntry(firstEntry);
		cart.addEntry(secondEntry);

		cartService.calculateCart(cart);

		assertEquals(new BigDecimal("0.11"), firstEntry.getTotal());
		assertEquals(new BigDecimal("0.11"), secondEntry.getTotal());
		assertEquals(new BigDecimal("0.22"), cart.getSubTotal());
		assertEquals(new BigDecimal("0.00"), cart.getDiscount());
		assertEquals(new BigDecimal("0.22"), cart.getTotal());
	}

	@Test
	@DisplayName("Calculate cart rounds after multiplying unit price by amount")
	public void calculateCartRoundsAfterMultiplyingUnitPriceByAmount() {
		ProductModel product = ProductModel.builder()
				.price(PriceModel.builder().price(0.105).build())
				.build();
		EntryModel entry = EntryModel.builder().id(1L).amount(3).product(product).build();
		CartModel cart = CartModel.builder().build();
		cart.addEntry(entry);

		cartService.calculateCart(cart);

		assertEquals(new BigDecimal("0.32"), entry.getTotal());
		assertEquals(new BigDecimal("0.32"), cart.getSubTotal());
		assertEquals(new BigDecimal("0.32"), cart.getTotal());
	}

	@Test
	@DisplayName("Calculate cart resets entry total when product is missing")
	public void calculateCartResetsEntryTotalWhenProductIsMissing() {
		EntryModel entry = EntryModel.builder()
				.amount(3)
				.total(new BigDecimal("99.99"))
				.build();
		CartModel cart = CartModel.builder().build();
		cart.addEntry(entry);

		cartService.calculateCart(cart);

		assertEquals(new BigDecimal("0.00"), entry.getTotal());
		assertEquals(new BigDecimal("0.00"), cart.getSubTotal());
	}

	@Test
	@DisplayName("Calculate cart case entry without product is ignored")
	public void calculateCartCaseEntryWithoutProductIsIgnored() {
		EntryModel entry = EntryModel.builder().id(1L).amount(3).build();
		entry.setTotal(new BigDecimal("99.99"));
		CartModel cart = CartModel.builder().build();
		cart.addEntry(entry);

		cartService.calculateCart(cart);

		assertEquals(new BigDecimal("0.00"), cart.getSubTotal());
		assertEquals(new BigDecimal("0.00"), entry.getTotal());
	}

	@Test
	@DisplayName("Add to card case success")
	public void addToCardCaseSuccess() {
		String code = "PR001";
		ProductModel product = ProductModel.builder().id(1L).code(code).price(PriceModel.builder().price(10.0).build()).build();
		CartModel cart = CartModel.builder().id(CART_ID).build();

		Mockito.when(productService.getProductByCode(code)).thenReturn(product);
		Mockito.when(productService.getAvailableStock(product.getId())).thenReturn(2L);
		Mockito.when(cartRepository.save(cart)).thenReturn(cart);

		CartModel result = cartService.addToCard(cart, code, 2);

		assertEquals(1, result.getEntries().size());
		assertEquals(new BigDecimal("20.00"), result.getSubTotal());
	}

	@Test
	@DisplayName("Add to cart merges quantity into existing entry for the same product")
	public void addToCardCaseSameProductMergesIntoExistingEntry() {
		String code = "PR001";
		ProductModel product = ProductModel.builder()
				.id(7L)
				.code(code)
				.price(PriceModel.builder().price(2.5).build())
				.build();
		EntryModel existingEntry = EntryModel.builder()
				.id(21L)
				.amount(2)
				.total(new BigDecimal("5.00"))
				.product(product)
				.build();
		CartModel cart = CartModel.builder().id(CART_ID).build();
		cart.addEntry(existingEntry);
		Mockito.when(productService.getProductByCode(code)).thenReturn(product);
		Mockito.when(productService.getAvailableStock(product.getId())).thenReturn(5L);
		Mockito.when(cartRepository.save(cart)).thenReturn(cart);

		CartModel result = cartService.addToCard(cart, code, 3);

		assertEquals(1, result.getEntries().size());
		assertEquals(5, existingEntry.getAmount());
		assertEquals(new BigDecimal("12.50"), existingEntry.getTotal());
		assertEquals(new BigDecimal("12.50"), result.getSubTotal());
	}

	@Test
	@DisplayName("Add to cart consolidates prior duplicate entries for the same product")
	public void addToCardCaseConsolidatesExistingDuplicateEntries() {
		String code = "PR001";
		ProductModel product = ProductModel.builder()
				.id(7L)
				.code(code)
				.price(PriceModel.builder().price(1.0).build())
				.build();
		EntryModel firstEntry = EntryModel.builder().id(21L).amount(2).product(product).build();
		EntryModel duplicateEntry = EntryModel.builder().id(22L).amount(1).product(product).build();
		CartModel cart = CartModel.builder().id(CART_ID).build();
		cart.addEntry(firstEntry);
		cart.addEntry(duplicateEntry);
		Mockito.when(productService.getProductByCode(code)).thenReturn(product);
		Mockito.when(productService.getAvailableStock(product.getId())).thenReturn(5L);
		Mockito.when(cartRepository.save(cart)).thenReturn(cart);

		CartModel result = cartService.addToCard(cart, code, 2);

		assertEquals(1, result.getEntries().size());
		assertEquals(5, firstEntry.getAmount());
		assertEquals(new BigDecimal("5.00"), firstEntry.getTotal());
	}

	@Test
	@DisplayName("Add to cart creates a separate entry for a different product")
	public void addToCardCaseDifferentProductCreatesNewEntry() {
		String code = "PR002";
		ProductModel existingProduct = ProductModel.builder()
				.id(1L)
				.code("PR001")
				.price(PriceModel.builder().price(10.0).build())
				.build();
		ProductModel newProduct = ProductModel.builder()
				.id(2L)
				.code(code)
				.price(PriceModel.builder().price(5.0).build())
				.build();
		CartModel cart = CartModel.builder().id(CART_ID).build();
		cart.addEntry(EntryModel.builder().id(1L).amount(1).product(existingProduct).build());
		Mockito.when(productService.getProductByCode(code)).thenReturn(newProduct);
		Mockito.when(productService.getAvailableStock(newProduct.getId())).thenReturn(2L);
		Mockito.when(cartRepository.save(cart)).thenReturn(cart);

		CartModel result = cartService.addToCard(cart, code, 1);

		assertEquals(2, result.getEntries().size());
		assertTrue(result.getEntries().stream().anyMatch(entry -> entry.getProduct().getId().equals(1L)));
		assertTrue(result.getEntries().stream().anyMatch(entry -> entry.getProduct().getId().equals(2L)));
	}

	@Test
	@DisplayName("Add to cart rejects an accumulated quantity above available stock")
	public void addToCardCaseAccumulatedQuantityExceedsStock() {
		String code = "PR001";
		ProductModel product = ProductModel.builder()
				.id(7L)
				.code(code)
				.price(PriceModel.builder().price(2.5).build())
				.build();
		EntryModel existingEntry = EntryModel.builder().id(21L).amount(4).product(product).build();
		CartModel cart = CartModel.builder().id(CART_ID).build();
		cart.addEntry(existingEntry);
		Mockito.when(productService.getProductByCode(code)).thenReturn(product);
		Mockito.when(productService.getAvailableStock(product.getId())).thenReturn(5L);

		assertThrows(InsufficientStockException.class, () -> cartService.addToCard(cart, code, 2));

		assertEquals(4, existingEntry.getAmount());
		assertEquals(1, cart.getEntries().size());
		verify(cartRepository, never()).save(any(CartModel.class));
	}

	@Test
	@DisplayName("Add to cart rejects a non-positive amount")
	public void addToCardCaseNonPositiveAmountIsRejected() {
		CartModel cart = CartModel.builder().id(CART_ID).build();

		assertThrows(IllegalArgumentException.class, () -> cartService.addToCard(cart, "PR001", 0));

		verify(productService, never()).getProductByCode(any());
	}

	@Test
	@DisplayName("Add to card case product without price should throw exception")
	public void addToCardCaseProductWithoutPriceShouldThrowException() {
		String code = "PR001";
		ProductModel product = ProductModel.builder().code(code).build();
		CartModel cart = CartModel.builder().id(CART_ID).build();

		Mockito.when(productService.getProductByCode(code)).thenReturn(product);

		assertThrows(CECartException.class, () -> cartService.addToCard(cart, code, 2));
	}

	@Test
	@DisplayName("Merge cart consolidates product entries and deletes the old cart")
	public void mergeCartCaseMovesEntriesFromOldCartAndDeletesIt() {
		CartModel currentCart = CartModel.builder().id(CART_ID).build();
		CartModel oldCart = CartModel.builder().id(UUID.randomUUID()).build();
		ProductModel existingProduct = ProductModel.builder().id(1L).build();
		ProductModel newProduct = ProductModel.builder().id(2L).build();
		ProductModel anotherNewProduct = ProductModel.builder().id(3L).build();
		EntryModel currentEntry = EntryModel.builder().id(1L).amount(2).product(existingProduct).build();
		currentCart.addEntry(EntryModel.builder().id(4L).amount(1).product(existingProduct).build());
		oldCart.addEntry(EntryModel.builder().id(2L).amount(3).product(existingProduct).build());
		oldCart.addEntry(EntryModel.builder().id(3L).amount(1).product(newProduct).build());
		oldCart.addEntry(EntryModel.builder().id(5L).amount(1).product(anotherNewProduct).build());
		currentCart.addEntry(currentEntry);

		cartService.mergeCart(currentCart, oldCart);

		assertEquals(3, currentCart.getEntries().size());
		assertEquals(6, currentEntry.getAmount());
		assertTrue(currentCart.getEntries().stream().anyMatch(entry -> entry.getProduct().getId().equals(2L)));
		assertTrue(currentCart.getEntries().stream().anyMatch(entry -> entry.getProduct().getId().equals(3L)));
		verify(cartRepository).delete(oldCart);
	}

	@Test
	@DisplayName("Remove entry case empty cart should throw exception")
	public void removeEntryCaseEmptyCartShouldThrowException() {
		CartModel cart = CartModel.builder().id(CART_ID).build();

		assertThrows(CECartException.class, () -> cartService.removeEntry(cart, 1L));
	}

	@Test
	@DisplayName("Remove entry case entry not found should throw exception")
	public void removeEntryCaseEntryNotFoundShouldThrowException() {
		CartModel cart = CartModel.builder().id(CART_ID).build();
		cart.addEntry(EntryModel.builder().id(1L).build());

		assertThrows(CJNotFoundException.class, () -> cartService.removeEntry(cart, 2L));
	}

	@Test
	@DisplayName("Remove entry case success should remove the entry and recalculate")
	public void removeEntryCaseSuccessShouldRemoveEntryAndRecalculate() {
		CartModel cart = CartModel.builder().id(CART_ID).build();
		cart.addEntry(EntryModel.builder().id(1L).build());

		Mockito.when(cartRepository.save(cart)).thenReturn(cart);

		CartModel result = cartService.removeEntry(cart, 1L);

		assertTrue(result.getEntries().isEmpty());
	}

	@Test
	@DisplayName("Update entry quantity case success should set the quantity and recalculate")
	public void updateEntryQuantityCaseSuccessShouldSetQuantityAndRecalculate() {
		ProductModel product = ProductModel.builder()
				.id(9L)
				.price(PriceModel.builder().price(12.5).build())
				.build();
		EntryModel entry = EntryModel.builder().id(10L).amount(2).product(product).build();
		CartModel cart = CartModel.builder().id(CART_ID).build();
		cart.addEntry(entry);
		Mockito.when(productService.getAvailableStock(product.getId())).thenReturn(5L);
		Mockito.when(cartRepository.save(cart)).thenReturn(cart);

		CartModel result = cartService.updateEntryQuantity(cart, 10L, 4);

		assertEquals(4, entry.getAmount());
		assertEquals(new BigDecimal("50.00"), entry.getTotal());
		assertEquals(new BigDecimal("50.00"), result.getSubTotal());
		verify(cartRepository).save(cart);
	}

	@Test
	@DisplayName("Update entry quantity should allow decrementing a stale quantity toward available stock")
	public void updateEntryQuantityCaseDecrementAboveCurrentStockIsAllowed() {
		ProductModel product = ProductModel.builder().id(11L).build();
		EntryModel entry = EntryModel.builder().id(12L).amount(4).product(product).build();
		CartModel cart = CartModel.builder().id(CART_ID).build();
		cart.addEntry(entry);
		Mockito.when(productService.getAvailableStock(product.getId())).thenReturn(2L);
		Mockito.when(cartRepository.save(cart)).thenReturn(cart);

		CartModel result = cartService.updateEntryQuantity(cart, 12L, 3);

		assertEquals(3, entry.getAmount());
		assertEquals(1, result.getEntries().size());
		verify(cartRepository).save(cart);
	}

	@Test
	@DisplayName("Update entry quantity rejects an increase beyond available stock")
	public void updateEntryQuantityCaseIncreaseExceedsStock() {
		ProductModel product = ProductModel.builder().id(13L).build();
		EntryModel entry = EntryModel.builder().id(14L).amount(1).product(product).build();
		CartModel cart = CartModel.builder().id(CART_ID).build();
		cart.addEntry(entry);
		Mockito.when(productService.getAvailableStock(product.getId())).thenReturn(2L);

		assertThrows(InsufficientStockException.class,
				() -> cartService.updateEntryQuantity(cart, 14L, 3));

		assertEquals(1, entry.getAmount());
		verify(cartRepository, never()).save(any(CartModel.class));
	}

	@Test
	@DisplayName("Update entry quantity rejects an entry that is not in the cart")
	public void updateEntryQuantityCaseEntryNotFound() {
		CartModel cart = CartModel.builder().id(CART_ID).build();
		cart.addEntry(EntryModel.builder().id(1L).amount(1).build());

		assertThrows(CJNotFoundException.class, () -> cartService.updateEntryQuantity(cart, 2L, 2));
		verify(cartRepository, never()).save(any(CartModel.class));
	}

	@Test
	@DisplayName("Update entry quantity rejects zero")
	public void updateEntryQuantityCaseAmountMustBePositive() {
		CartModel cart = CartModel.builder().id(CART_ID).build();

		assertThrows(IllegalArgumentException.class, () -> cartService.updateEntryQuantity(cart, 1L, 0));
	}
}
