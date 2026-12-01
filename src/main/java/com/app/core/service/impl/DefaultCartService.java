package com.app.core.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;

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
import com.app.core.service.CartService;
import com.app.core.service.ProductService;
import com.app.core.service.UserService;
import com.app.core.utils.Constant;
import com.app.core.utils.CustomCodeException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RequiredArgsConstructor
@Service
@Slf4j
public class DefaultCartService implements CartService{

	private static final BigDecimal ZERO_MONEY = new BigDecimal("0.00");
	
	private final CartRepository cartRepository;
	private final UserService userService;
	private final ProductService productService;
	
	@Override
	@Transactional
	public CartModel save(CartModel cartModel) {
		Assert.notNull(cartModel, "cart cannot be null");
		
		return cartRepository.save(cartModel);
	}
	
	@Override
	@Transactional
	public CartModel getCart() {		
		
		// The cart generator always return any cart
		return generateCart(null);
	}
	
	@Override
	@Transactional
	public CartModel getCart(String uuid) {		
		
		// If the UUID does not comply with the format, null is sent to the cart generator
		if(Pattern.compile(Constant.UUID_REGEX).matcher(uuid).matches()) {
			return generateCart(UUID.fromString(uuid));
		} else {
			return generateCart(null);
		}
	}	
	
	private CartModel generateCart(UUID uuid) {		
		
		// If user session is not anonymous, get cart by id or create new cart for user session
		if(!userService.isAnonymousSession()) {			
			UserModel userSession = userService.getSessionUser();			
			
			// If cart session is null, create new cart for user in session
			CartModel cartSession = cartRepository.findCartAvailableByUser(userSession.getId(), CType.CART).stream().findFirst().orElse(null);			
			if(ObjectUtils.isEmpty(cartSession)) {				
				CartModel newCart = CartModel.builder()
						.user(userSession)
						.build();				
				calculateCart(newCart);				
				
				cartSession = cartRepository.save(newCart);				
				log.info("[Commerce] Create cart for user session success");
			}
						
			// If exits anonymous cart for UUID with anonymous user role, merge anonymous cart with  user cart in session 
			CartModel cartAnonymousDb = cartRepository.findCartByIdAndUserRole(uuid, CType.CART,Role.ANONYMOUS).stream().findFirst().orElse(null);
			if(ObjectUtils.isNotEmpty(cartAnonymousDb)) {
				mergeCart(cartSession, cartAnonymousDb);
				calculateCart(cartSession);				
				
				cartSession = cartRepository.save(cartSession);
				log.info("[Commerce] Merge and save cart session with cart anonymous success");
			}
			
			return cartSession;			
		}
		
		// If user session is anonymous, get cart anonymous or create new cart for user anonymous 
		CartModel cartAnonymousDb = cartRepository.findCartByIdAndUserRole(uuid, CType.CART, Role.ANONYMOUS).stream().findFirst().orElse(null);		
		if(ObjectUtils.isNotEmpty(cartAnonymousDb)) {
			return cartAnonymousDb;
		}
		
		UserModel user = userService.generateUserAnonymous();		
		cartAnonymousDb = CartModel.builder()
				.user(user)
				.build();
		calculateCart(cartAnonymousDb);		
		return  cartRepository.save(cartAnonymousDb);
	}
	
	@Override
	public void validateIfExistsCartById(String uuid) {
		
		// Throw not found exception if validate cart not found cart by UUID
		if(!existsCartByIdResult(uuid)) {
			throw new CJNotFoundException(CustomCodeException.CODE_404, "Cart with id [ "+uuid+ " ] not found");
		}
	}

	@Override
	public Boolean existsCartById(String uuid) {
		
		// Return  boolean if validate cart not found cart by UUID
		return existsCartByIdResult(uuid);
	}
	
	Boolean existsCartByIdResult(String uuid) {
		if(!Pattern.compile(Constant.UUID_REGEX).matcher(uuid).matches()) {
			return false;	
		}			
		
		CartModel cartAnonymousDb = cartRepository.findCartByIdAndUserRole(UUID.fromString(uuid), CType.CART, Role.ANONYMOUS)
				.stream()
				.findFirst()
				.orElse(null);		
		if(ObjectUtils.isEmpty(cartAnonymousDb) && userService.isAnonymousSession()) {
			return false;
		}		
		
		return true;
	}

	@Override
	@Transactional
	public void calculateCart(CartModel cartModel) {
		Assert.notNull(cartModel, "Cart cannot be null");
		
		BigDecimal subTotal = ZERO_MONEY;
		BigDecimal discount = ZERO_MONEY;
		
		// If cart is empty, set sub total, discount and total in zero
		if(CollectionUtils.isEmpty(cartModel.getEntries())) {
			cartModel.setSubTotal(ZERO_MONEY);
			cartModel.setDiscount(ZERO_MONEY);
			cartModel.setTotal(ZERO_MONEY);
			return ;
		}
		
		for (EntryModel entry : cartModel.getEntries()) {
			// Validate
			if (ObjectUtils.isEmpty(entry.getProduct())) {
				entry.setTotal(ZERO_MONEY);
				continue;
			}
			
			ProductModel product = entry.getProduct();
			
			if (ObjectUtils.isEmpty(product.getPrice())) {
				entry.setTotal(ZERO_MONEY);
				continue;
			}
			
			// Calculate
			PriceModel price = product.getPrice();
			BigDecimal entryTotal = BigDecimal.valueOf(price.getPrice())
					.multiply(BigDecimal.valueOf(entry.getAmount()))
					.setScale(2, RoundingMode.HALF_UP);
			
			// set entry total
			entry.setTotal(entryTotal);
			
			subTotal = subTotal.add(entryTotal);
			log.info("[Commerce] Calculate cart success");
		}
		
		// TODO get Discount
		
		BigDecimal total = subTotal.subtract(discount).setScale(2, RoundingMode.HALF_UP);
		
		cartModel.setSubTotal(subTotal.setScale(2, RoundingMode.HALF_UP));
		cartModel.setDiscount(discount.setScale(2, RoundingMode.HALF_UP));
		cartModel.setTotal(total);
	}

	@Override
	@Transactional
	public CartModel addToCard(CartModel cart, String codeProduct, Integer amount) {
		Assert.notNull(cart, "cart cannot be null for addToCard");
		Assert.notNull(codeProduct, "codeProduct cannot be null for addToCard");
		Assert.notNull(amount, "amount cannot be null for addToCard");
		if (amount <= 0) {
			throw new IllegalArgumentException("amount must be greater than zero");
		}
		
		ProductModel product = productService.getProductByCode(codeProduct);
		
		if(ObjectUtils.isEmpty(product)) {
			throw new CECartException(CustomCodeException.CODE_500, "Product not found");
		}

		if(ObjectUtils.isEmpty(product.getPrice())) {
			throw new CECartException(CustomCodeException.CODE_500, "Price not found");
		}

		if (product.getId() == null) {
			throw new CECartException(CustomCodeException.CODE_500, "Product id not found");
		}

		List<EntryModel> matchingEntries = findEntriesByProductId(cart, product.getId());
		EntryModel existingEntry = matchingEntries.isEmpty() ? null : matchingEntries.get(0);
		long existingAmount = 0;
		for (EntryModel matchingEntry : matchingEntries) {
			if (matchingEntry.getAmount() != null) {
				existingAmount = Math.addExact(existingAmount, matchingEntry.getAmount());
			}
		}
		long accumulatedAmount = Math.addExact(existingAmount, amount);
		if (accumulatedAmount > Integer.MAX_VALUE) {
			throw new IllegalArgumentException("The accumulated product amount is too large");
		}

		Long availableStockResult = productService.getAvailableStock(product.getId());
		long availableStock = availableStockResult == null ? 0L : availableStockResult;
		if (accumulatedAmount > availableStock) {
			throw new InsufficientStockException(
					"Insufficient stock for product " + product.getId()
							+ ": requested " + accumulatedAmount + ", available " + availableStock);
		}

		if (existingEntry == null) {
			cart.addEntry(EntryModel.builder()
					.amount(amount)
					.product(product)
					.build());
		} else {
			existingEntry.setProduct(product);
			existingEntry.setAmount((int) accumulatedAmount);
			matchingEntries.stream()
					.skip(1)
					.forEach(cart::removeEntry);
		}
		
		calculateCart(cart);
        return cartRepository.save(cart);
	}

	@Override
	@Transactional
	public CartModel updateEntryQuantity(CartModel cart, Long entryId, Integer amount) {
		Assert.notNull(cart, "cart cannot be null");
		Assert.notNull(entryId, "entry id cannot be null");
		Assert.notNull(amount, "amount cannot be null");
		if (amount < 1) {
			throw new IllegalArgumentException("amount must be at least 1");
		}

		EntryModel entryFound = CollectionUtils.isEmpty(cart.getEntries())
				? null
				: cart.getEntries().stream()
						.filter(entry -> Objects.equals(entry.getId(), entryId))
						.findFirst()
						.orElse(null);
		if (entryFound == null) {
			throw new CJNotFoundException(
					CustomCodeException.CODE_404,
					"Entry with id [" + entryId + "] not found in cart");
		}

		int currentAmount = entryFound.getAmount() == null ? 0 : entryFound.getAmount();
		if (amount > currentAmount) {
			ProductModel product = entryFound.getProduct();
			Long availableStockResult = product == null || product.getId() == null
					? null
					: productService.getAvailableStock(product.getId());
			long availableStock = availableStockResult == null ? 0L : availableStockResult;
			if (amount > availableStock) {
				throw new InsufficientStockException(
						"Insufficient stock for product "
								+ (product == null ? null : product.getId())
								+ ": requested " + amount + ", available " + availableStock);
			}
		}

		entryFound.setAmount(amount);
		calculateCart(cart);
		return cartRepository.save(cart);
	}

	private List<EntryModel> findEntriesByProductId(CartModel cart, Long productId) {
		if (CollectionUtils.isEmpty(cart.getEntries())) {
			return List.of();
		}
		return cart.getEntries().stream()
				.filter(entry -> entry.getProduct() != null
						&& Objects.equals(entry.getProduct().getId(), productId))
				.sorted(Comparator.comparing(EntryModel::getId, Comparator.nullsLast(Long::compareTo)))
				.toList();
	}

	@Override
	@Transactional
	public void mergeCart(CartModel currentCart, CartModel oldCart) {
		Assert.notNull(currentCart, "current cart cannot be null");
		Assert.notNull(oldCart, "old cart cannot be null");
		
		if(!CollectionUtils.isEmpty(oldCart.getEntries())) {
			Map<Long, EntryModel> entriesByProductId = new HashMap<>();
			List<EntryModel> currentEntries = new ArrayList<>(currentCart.getEntries());
			currentEntries.sort(Comparator.comparing(EntryModel::getId, Comparator.nullsLast(Long::compareTo)));
			currentEntries.stream()
					.filter(entry -> entry.getProduct() != null && entry.getProduct().getId() != null)
					.forEach(entry -> {
						Long productId = entry.getProduct().getId();
						EntryModel existingEntry = entriesByProductId.putIfAbsent(productId, entry);
						if (existingEntry != null) {
							existingEntry.setAmount(Math.addExact(existingEntry.getAmount(), entry.getAmount()));
							currentCart.removeEntry(entry);
						}
					});

			oldCart.getEntries().forEach(oldEntry -> {
				Long productId = oldEntry.getProduct() == null ? null : oldEntry.getProduct().getId();
				EntryModel existingEntry = productId == null ? null : entriesByProductId.get(productId);
				if (existingEntry != null) {
					existingEntry.setAmount(Math.addExact(existingEntry.getAmount(), oldEntry.getAmount()));
					return;
				}

				EntryModel copiedEntry = EntryModel.builder()
						.amount(oldEntry.getAmount())
						.total(oldEntry.getTotal())
						.product(oldEntry.getProduct())
						.build();
				currentCart.addEntry(copiedEntry);
				if (productId != null) {
					entriesByProductId.put(productId, copiedEntry);
				}
			});
		}		
		
		cartRepository.delete(oldCart);	 
		log.info("[Commerce] Merge cart success");
	}

	@Override
	public CartModel removeEntry(CartModel cart, Long entryId) {
		Assert.notNull(cart, "cart cannot be null");
		Assert.notNull(entryId, "entry id cannot be null");
		
		if(CollectionUtils.isEmpty(cart.getEntries())) {
			throw new CECartException(CustomCodeException.CODE_500, "No entries found to delete");
		}
		
		EntryModel entryFound = cart.getEntries()
				.stream()
				.filter(entry -> entry.getId() == entryId)
				.findFirst()
				.orElseThrow(() -> new CJNotFoundException(CustomCodeException.CODE_404, "Entry with id ["+entryId+ "] not found"));	
		
		cart.removeEntry(entryFound);
		
		calculateCart(cart);		
		return  cartRepository.save(cart);
	}	

}
