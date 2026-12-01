package com.app.core.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import com.app.core.entity.model.CType;
import com.app.core.entity.model.CartModel;
import com.app.core.entity.model.CategoryModel;
import com.app.core.entity.model.EntryModel;
import com.app.core.entity.model.PriceModel;
import com.app.core.entity.model.ProductModel;
import com.app.core.entity.model.UserModel;
import com.app.core.security.entity.Role;

/**
 * Usa el datasource definido por el perfil Maven activo (h2 o postgresql),
 * tal como lo hace la aplicacion en runtime. Ejecutar con:
 * ./mvnw test -Ph2 (default) o ./mvnw test -Ppostgresql
 */
@DataJpaTest
@Transactional
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
public class CartRepositoryTest {

	@Autowired
	private CartRepository cartRepository;
	@Autowired
	private TestEntityManager testEntityManager;

	private UserModel registeredUser;
	private UserModel anonymousUser;
	private CartModel cartOfRegisteredUser;
	private CartModel cartOfAnonymousUser;

	@BeforeEach
	void setUp() {
		cartRepository.deleteAll();

		registeredUser = testEntityManager.persist(UserModel.builder()
				.username("gianValentin")
				.firstname("giancarlo")
				.password("1234")
				.email("giancarlo@valentin.com")
				.role(Role.USER)
				.build());

		anonymousUser = testEntityManager.persist(UserModel.builder()
				.username("anonymous-" + UUID.randomUUID())
				.role(Role.ANONYMOUS)
				.build());

		cartOfRegisteredUser = testEntityManager.persist(CartModel.builder()
				.user(registeredUser)
				.type(CType.CART)
				.build());

		cartOfAnonymousUser = testEntityManager.persist(CartModel.builder()
				.user(anonymousUser)
				.type(CType.CART)
				.build());
	}

	@Test
	@DisplayName("Find cart available by user case found")
	public void findCartAvailableByUserCaseFound() {
		List<CartModel> carts = cartRepository.findCartAvailableByUser(registeredUser.getId(), CType.CART);

		assertThat(carts).hasSize(1);
		assertThat(carts.get(0).getId()).isEqualTo(cartOfRegisteredUser.getId());
	}

	@Test
	@DisplayName("Find cart available by user case not found")
	public void findCartAvailableByUserCaseNotFound() {
		List<CartModel> carts = cartRepository.findCartAvailableByUser(UUID.randomUUID(), CType.CART);

		assertThat(carts).isEmpty();
	}

	@Test
	@DisplayName("Find cart by id and user role case found")
	public void findCartByIdAndUserRoleCaseFound() {
		List<CartModel> carts = cartRepository.findCartByIdAndUserRole(cartOfAnonymousUser.getId(), CType.CART, Role.ANONYMOUS);

		assertThat(carts).hasSize(1);
		assertThat(carts.get(0).getId()).isEqualTo(cartOfAnonymousUser.getId());
	}

	@Test
	@DisplayName("Find cart by id and user role case role does not match")
	public void findCartByIdAndUserRoleCaseRoleDoesNotMatch() {
		List<CartModel> carts = cartRepository.findCartByIdAndUserRole(cartOfAnonymousUser.getId(), CType.CART, Role.USER);

		assertThat(carts).isEmpty();
	}

	@Test
	@DisplayName("Find carts by user, type and role case found as list")
	public void findCartsByUserAndCTypeAndUserRoleCaseFoundAsList() {
		List<CartModel> carts = cartRepository.findCartsByUserAndCTypeAndUserRole(registeredUser.getId(), CType.CART, Role.USER);

		assertThat(carts).hasSize(1);
	}

	@Test
	@DisplayName("Find carts by user, type and role case found as page")
	public void findCartsByUserAndCTypeAndUserRoleCaseFoundAsPage() {
		Page<CartModel> carts = cartRepository.findCartsByUserAndCTypeAndUserRole(registeredUser.getId(), CType.CART, Role.USER,
				PageRequest.of(0, 10));

		assertThat(carts.getTotalElements()).isEqualTo(1);
	}

	@Test
	@DisplayName("Find order carts across users and filter by type and role")
	public void findCartsByCTypeAndUserRoleCaseFoundAsListAndPage() {
		UserModel anotherRegisteredUser = testEntityManager.persist(UserModel.builder()
				.username("registered-" + UUID.randomUUID())
				.firstname("another")
				.role(Role.USER)
				.build());
		CartModel firstOrder = testEntityManager.persist(CartModel.builder()
				.user(registeredUser)
				.type(CType.ORDER)
				.build());
		CartModel secondOrder = testEntityManager.persist(CartModel.builder()
				.user(anotherRegisteredUser)
				.type(CType.ORDER)
				.build());
		testEntityManager.persist(CartModel.builder()
				.user(anonymousUser)
				.type(CType.ORDER)
				.build());
		testEntityManager.flush();

		List<CartModel> orders = cartRepository.findCartsByCTypeAndUserRole(CType.ORDER, Role.USER);
		Page<CartModel> orderPage = cartRepository.findCartsByCTypeAndUserRole(
				CType.ORDER, Role.USER, PageRequest.of(0, 1));

		assertThat(orders).extracting(CartModel::getId)
				.containsExactlyInAnyOrder(firstOrder.getId(), secondOrder.getId());
		assertThat(orderPage.getTotalElements()).isEqualTo(2);
		assertThat(orderPage.getContent()).hasSize(1);
		assertThat(orderPage.getContent().get(0).getType()).isEqualTo(CType.ORDER);
		assertThat(orderPage.getContent().get(0).getUser().getRole()).isEqualTo(Role.USER);
	}

	@Test
	@DisplayName("Find only the session user's orders by user id, type, and role")
	public void findSessionOrdersByUserTypeAndRoleCaseFoundAsListAndPage() {
		UserModel anotherRegisteredUser = testEntityManager.persist(UserModel.builder()
				.username("other-" + UUID.randomUUID())
				.role(Role.USER)
				.build());
		CartModel sessionOrder = testEntityManager.persist(CartModel.builder()
				.user(registeredUser)
				.type(CType.ORDER)
				.build());
		testEntityManager.persist(CartModel.builder()
				.user(anotherRegisteredUser)
				.type(CType.ORDER)
				.build());
		testEntityManager.persist(CartModel.builder()
				.user(registeredUser)
				.type(CType.CART)
				.build());
		testEntityManager.flush();

		List<CartModel> orders = cartRepository.findCartsByUserAndCTypeAndUserRole(
				registeredUser.getId(), CType.ORDER, Role.USER);
		Page<CartModel> orderPage = cartRepository.findCartsByUserAndCTypeAndUserRole(
				registeredUser.getId(), CType.ORDER, Role.USER, PageRequest.of(0, 5));

		assertThat(orders).extracting(CartModel::getId).containsExactly(sessionOrder.getId());
		assertThat(orderPage.getTotalElements()).isEqualTo(1);
		assertThat(orderPage.getContent()).extracting(CartModel::getId).containsExactly(sessionOrder.getId());
	}

	@Test
	@DisplayName("Find an order by order id, session user id, order type, and user role")
	public void findSessionOrderByIdAndUserTypeAndRoleCaseFound() {
		CartModel sessionOrder = testEntityManager.persist(CartModel.builder()
				.user(registeredUser)
				.type(CType.ORDER)
				.build());
		UserModel anotherRegisteredUser = testEntityManager.persist(UserModel.builder()
				.username("other-order-owner-" + UUID.randomUUID())
				.role(Role.USER)
				.build());
		testEntityManager.persist(CartModel.builder()
				.user(anotherRegisteredUser)
				.type(CType.ORDER)
				.build());
		testEntityManager.flush();

		List<CartModel> matchingOrder = cartRepository.findByCartIdAndUserIdAndCTypeAndUserRole(
				sessionOrder.getId(), registeredUser.getId(), CType.ORDER, Role.USER);
		List<CartModel> otherUserOrder = cartRepository.findByCartIdAndUserIdAndCTypeAndUserRole(
				sessionOrder.getId(), anotherRegisteredUser.getId(), CType.ORDER, Role.USER);
		List<CartModel> wrongType = cartRepository.findByCartIdAndUserIdAndCTypeAndUserRole(
				sessionOrder.getId(), registeredUser.getId(), CType.CART, Role.USER);
		List<CartModel> wrongRole = cartRepository.findByCartIdAndUserIdAndCTypeAndUserRole(
				sessionOrder.getId(), registeredUser.getId(), CType.ORDER, Role.ANONYMOUS);

		assertThat(matchingOrder).extracting(CartModel::getId).containsExactly(sessionOrder.getId());
		assertThat(otherUserOrder).isEmpty();
		assertThat(wrongType).isEmpty();
		assertThat(wrongRole).isEmpty();
	}

	@Test
	@DisplayName("Find by cart id, user id, type and role case found")
	public void findByCartIdAndUserIdAndCTypeAndUserRoleCaseFound() {
		List<CartModel> carts = cartRepository.findByCartIdAndUserIdAndCTypeAndUserRole(
				cartOfRegisteredUser.getId(), registeredUser.getId(), CType.CART, Role.USER);

		assertThat(carts).hasSize(1);
	}

	@Test
	@DisplayName("Find by cart id, user id, type and role case not found")
	public void findByCartIdAndUserIdAndCTypeAndUserRoleCaseNotFound() {
		List<CartModel> carts = cartRepository.findByCartIdAndUserIdAndCTypeAndUserRole(
				cartOfRegisteredUser.getId(), anonymousUser.getId(), CType.CART, Role.USER);

		assertThat(carts).isEmpty();
	}

	@Test
	@DisplayName("Save cart case success")
	public void saveCartCaseSuccess() {
		CartModel newCart = CartModel.builder().user(registeredUser).build();

		CartModel savedCart = cartRepository.save(newCart);

		assertThat(savedCart).isNotNull();
		assertThat(savedCart.getId()).isNotNull();
	}

	@Test
	@DisplayName("Delete cart case success")
	public void deleteCartCaseSuccess() {
		cartRepository.deleteById(cartOfRegisteredUser.getId());

		assertThat(cartRepository.findById(cartOfRegisteredUser.getId())).isEmpty();
	}

	@Test
	@DisplayName("Persists cart and entry money values with two decimal places")
	public void persistsMoneyValuesWithTwoDecimalPlaces() {
		CategoryModel category = testEntityManager.persist(CategoryModel.builder()
				.name("Money category")
				.build());
		ProductModel product = testEntityManager.persist(ProductModel.builder()
				.code("MONEY-" + UUID.randomUUID())
				.name("Money product")
				.category(category)
				.price(PriceModel.builder().price(1.0).build())
				.build());
		CartModel cart = CartModel.builder()
				.user(registeredUser)
				.subTotal(new BigDecimal("0.22"))
				.discount(new BigDecimal("0.00"))
				.total(new BigDecimal("0.22"))
				.build();
		cart.addEntry(EntryModel.builder()
				.amount(2)
				.total(new BigDecimal("0.22"))
				.product(product)
				.build());

		cartRepository.saveAndFlush(cart);
		UUID cartId = cart.getId();
		testEntityManager.clear();

		CartModel persistedCart = cartRepository.findById(cartId).orElseThrow();

		assertThat(persistedCart.getSubTotal()).isEqualTo(new BigDecimal("0.22"));
		assertThat(persistedCart.getDiscount()).isEqualTo(new BigDecimal("0.00"));
		assertThat(persistedCart.getTotal()).isEqualTo(new BigDecimal("0.22"));
		assertThat(persistedCart.getEntries())
				.singleElement()
				.extracting(EntryModel::getTotal)
				.isEqualTo(new BigDecimal("0.22"));
		assertThat(persistedCart.getSubTotal().scale()).isEqualTo(2);
		assertThat(persistedCart.getEntries().iterator().next().getTotal().scale()).isEqualTo(2);
	}
}
