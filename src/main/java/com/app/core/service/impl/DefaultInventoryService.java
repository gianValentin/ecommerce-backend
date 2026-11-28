package com.app.core.service.impl;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.app.core.entity.model.CartModel;
import com.app.core.entity.model.EntryModel;
import com.app.core.entity.dto.inventory.InventoryStockItemDTO;
import com.app.core.entity.model.InventoryMovementModel;
import com.app.core.entity.model.InventoryMovementType;
import com.app.core.entity.model.ProductModel;
import com.app.core.entity.model.ProductStockModel;
import com.app.core.entity.model.WarehouseModel;
import com.app.core.exception.CJNotFoundException;
import com.app.core.exception.InsufficientStockException;
import com.app.core.repository.InventoryMovementRepository;
import com.app.core.repository.ProductRepository;
import com.app.core.repository.ProductStockRepository;
import com.app.core.repository.WarehouseRepository;
import com.app.core.service.InventoryService;
import com.app.core.utils.CustomCodeException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DefaultInventoryService implements InventoryService {

	private final ProductRepository productRepository;
	private final WarehouseRepository warehouseRepository;
	private final ProductStockRepository productStockRepository;
	private final InventoryMovementRepository inventoryMovementRepository;

	@Override
	@Transactional(readOnly = true)
	public List<WarehouseModel> getWarehouses() {
		return warehouseRepository.findAllByOrderByCodeAsc();
	}

	@Override
	@Transactional
	public WarehouseModel createWarehouse(String code, String name) {
		Assert.hasText(code, "warehouse code cannot be empty");
		Assert.hasText(name, "warehouse name cannot be empty");
		String normalizedCode = code.trim().toUpperCase();
		if (warehouseRepository.findByCode(normalizedCode).isPresent()) {
			throw new IllegalArgumentException("Warehouse code already exists: " + normalizedCode);
		}
		return warehouseRepository.save(WarehouseModel.builder()
				.code(normalizedCode)
				.name(name.trim())
				.active(true)
				.build());
	}

	@Override
	@Transactional(readOnly = true)
	public List<ProductStockModel> getStockForProduct(Long productId) {
		Assert.notNull(productId, "product id cannot be null");
		ProductModel product = productRepository.findById(productId)
				.orElseThrow(() -> new CJNotFoundException(
						CustomCodeException.CODE_404, "Product with id [" + productId + "] not found"));
		List<ProductStockModel> persistedStocks = productStockRepository.findByProductIdOrderByWarehouseCodeAsc(productId);
		Map<Long, ProductStockModel> stocksByWarehouse = new HashMap<>();
		persistedStocks.forEach(stock -> stocksByWarehouse.put(stock.getWarehouse().getId(), stock));
		List<ProductStockModel> result = new ArrayList<>();
		for (WarehouseModel warehouse : warehouseRepository.findAllByActiveTrueOrderByCodeAsc()) {
			result.add(stocksByWarehouse.getOrDefault(warehouse.getId(), ProductStockModel.builder()
					.product(product)
					.warehouse(warehouse)
					.quantity(0)
					.build()));
		}
		return result;
	}

	@Override
	@Transactional(readOnly = true)
	public Page<InventoryStockItemDTO> getStockList(Long warehouseId, String search, Pageable pageable) {
		Assert.notNull(pageable, "pageable cannot be null");
		String normalizedSearch = search == null || search.isBlank()
				? ""
				: search.trim().toLowerCase(Locale.ROOT);
		return productStockRepository.findInventoryBalances(warehouseId, normalizedSearch, pageable);
	}

	@Override
	@Transactional
	public ProductStockModel adjustStock(
			Long productId, Long warehouseId, int quantityDelta, String reason, String actor) {
		Assert.notNull(productId, "product id cannot be null");
		Assert.notNull(warehouseId, "warehouse id cannot be null");
		Assert.hasText(reason, "adjustment reason cannot be empty");
		if (quantityDelta == 0) {
			throw new IllegalArgumentException("quantityDelta cannot be zero");
		}

		ProductModel product = productRepository.findById(productId)
				.orElseThrow(() -> new CJNotFoundException(
						CustomCodeException.CODE_404, "Product with id [" + productId + "] not found"));
		WarehouseModel warehouse = warehouseRepository.findById(warehouseId)
				.orElseThrow(() -> new CJNotFoundException(
						CustomCodeException.CODE_404, "Warehouse with id [" + warehouseId + "] not found"));

		ProductStockModel stock = productStockRepository
				.findByProductIdAndWarehouseIdForUpdate(productId, warehouseId)
				.orElseGet(() -> {
					if (quantityDelta < 0) {
						throw new InsufficientStockException(
								"Cannot remove stock: product " + productId + " has no balance in warehouse " + warehouseId);
					}
					return ProductStockModel.builder()
							.product(product)
							.warehouse(warehouse)
							.quantity(0)
							.build();
				});

		long updatedQuantity = (long) stock.getQuantity() + quantityDelta;
		if (updatedQuantity < 0) {
			throw new InsufficientStockException(
					"Stock adjustment would make product " + productId + " negative in warehouse " + warehouseId);
		}
		if (updatedQuantity > Integer.MAX_VALUE) {
			throw new IllegalArgumentException("Stock quantity exceeds the supported maximum");
		}
		stock.setQuantity((int) updatedQuantity);
		ProductStockModel savedStock = productStockRepository.save(stock);

		inventoryMovementRepository.save(InventoryMovementModel.builder()
				.productStock(savedStock)
				.type(quantityDelta > 0 ? InventoryMovementType.RECEIPT : InventoryMovementType.ADJUSTMENT)
				.quantityDelta(quantityDelta)
				.reason(reason.trim())
				.createdBy(actor)
				.build());
		return savedStock;
	}

	@Override
	@Transactional
	public void transferStock(Long productId, Long sourceWarehouseId, Long destinationWarehouseId,
			int quantity, String reason, String actor) {
		Assert.notNull(productId, "product id cannot be null");
		Assert.notNull(sourceWarehouseId, "source warehouse id cannot be null");
		Assert.notNull(destinationWarehouseId, "destination warehouse id cannot be null");
		Assert.hasText(reason, "transfer reason cannot be empty");
		if (sourceWarehouseId.equals(destinationWarehouseId)) {
			throw new IllegalArgumentException("Source and destination warehouses must be different");
		}
		if (quantity <= 0) {
			throw new IllegalArgumentException("Transfer quantity must be greater than zero");
		}
		ProductModel product = productRepository.findById(productId)
				.orElseThrow(() -> new CJNotFoundException(
						CustomCodeException.CODE_404, "Product with id [" + productId + "] not found"));
		WarehouseModel sourceWarehouse = warehouseRepository.findById(sourceWarehouseId)
				.orElseThrow(() -> new CJNotFoundException(
						CustomCodeException.CODE_404, "Warehouse with id [" + sourceWarehouseId + "] not found"));
		WarehouseModel destinationWarehouse = warehouseRepository.findById(destinationWarehouseId)
				.orElseThrow(() -> new CJNotFoundException(
						CustomCodeException.CODE_404, "Warehouse with id [" + destinationWarehouseId + "] not found"));
		if (!sourceWarehouse.isActive() || !destinationWarehouse.isActive()) {
			throw new IllegalArgumentException("Stock transfers require active warehouses");
		}

		// Lock the product balances in warehouse-id order, the same order as checkout.
		List<ProductStockModel> lockedStocks =
				productStockRepository.findByProductIdOrderByWarehouseIdForUpdate(productId);
		ProductStockModel source = lockedStocks.stream()
				.filter(stock -> stock.getWarehouse().getId().equals(sourceWarehouseId))
				.findFirst()
				.orElseThrow(() -> new InsufficientStockException(
						"No stock for product " + productId + " in warehouse " + sourceWarehouseId));
		if (source.getQuantity() < quantity) {
			throw new InsufficientStockException(
					"Insufficient stock in warehouse " + sourceWarehouseId + ": requested " + quantity
							+ ", available " + source.getQuantity());
		}
		ProductStockModel destination = lockedStocks.stream()
				.filter(stock -> stock.getWarehouse().getId().equals(destinationWarehouseId))
				.findFirst()
				.orElseGet(() -> ProductStockModel.builder()
						.product(product)
						.warehouse(destinationWarehouse)
						.quantity(0)
						.build());

		long destinationQuantity = (long) destination.getQuantity() + quantity;
		if (destinationQuantity > Integer.MAX_VALUE) {
			throw new IllegalArgumentException("Destination stock quantity exceeds the supported maximum");
		}
		source.setQuantity(source.getQuantity() - quantity);
		destination.setQuantity((int) destinationQuantity);
		productStockRepository.save(source);
		ProductStockModel savedDestination = productStockRepository.save(destination);
		inventoryMovementRepository.save(InventoryMovementModel.builder()
				.productStock(source)
				.type(InventoryMovementType.TRANSFER_OUT)
				.quantityDelta(-quantity)
				.reason(reason.trim())
				.createdBy(actor)
				.build());
		inventoryMovementRepository.save(InventoryMovementModel.builder()
				.productStock(savedDestination)
				.type(InventoryMovementType.TRANSFER_IN)
				.quantityDelta(quantity)
				.reason(reason.trim())
				.createdBy(actor)
				.build());
	}

	@Override
	@Transactional(readOnly = true)
	public List<InventoryMovementModel> getMovementsForProduct(Long productId) {
		if (!productRepository.existsById(productId)) {
			throw new CJNotFoundException(CustomCodeException.CODE_404, "Product with id [" + productId + "] not found");
		}
		return inventoryMovementRepository.findByProductIdOrderByCreatedAtDesc(productId);
	}

	@Override
	@Transactional
	public void deductForOrder(CartModel order) {
		Assert.notNull(order, "order cannot be null");
		Assert.notNull(order.getId(), "order id cannot be null");
		Assert.notEmpty(order.getEntries(), "order must contain entries");

		Map<Long, List<EntryModel>> entriesByProduct = new TreeMap<>();
		for (EntryModel entry : order.getEntries()) {
			if (entry.getProduct() == null || entry.getProduct().getId() == null) {
				throw new IllegalArgumentException("Every order entry must reference a persisted product");
			}
			if (entry.getAmount() == null || entry.getAmount() <= 0) {
				throw new IllegalArgumentException("Order quantities must be greater than zero");
			}
			entriesByProduct.computeIfAbsent(entry.getProduct().getId(), ignored -> new ArrayList<>()).add(entry);
		}

		List<Allocation> allocations = new ArrayList<>();
		Map<ProductStockModel, Integer> quantitiesToDeduct = new LinkedHashMap<>();

		// Lock and plan every product before changing any balance. A shortage therefore
		// cannot leave a partially reserved order, even before transaction rollback.
		for (Map.Entry<Long, List<EntryModel>> productEntries : entriesByProduct.entrySet()) {
			Long productId = productEntries.getKey();
			List<ProductStockModel> stocks =
					productStockRepository.findByProductIdOrderByWarehouseIdForUpdate(productId);
			long required = productEntries.getValue().stream().mapToLong(EntryModel::getAmount).sum();
			long available = stocks.stream().mapToLong(ProductStockModel::getQuantity).sum();
			if (available < required) {
				throw new InsufficientStockException(
						"Insufficient stock for product " + productId + ": requested " + required + ", available " + available);
			}

			Map<ProductStockModel, Integer> remainingByStock = new HashMap<>();
			stocks.forEach(stock -> remainingByStock.put(stock, stock.getQuantity()));
			List<EntryModel> orderedEntries = productEntries.getValue().stream()
					.sorted(Comparator.comparing(EntryModel::getId, Comparator.nullsLast(Long::compareTo)))
					.toList();
			for (EntryModel entry : orderedEntries) {
				int remaining = entry.getAmount();
				for (ProductStockModel stock : stocks) {
					int stockAvailable = remainingByStock.get(stock);
					int allocated = Math.min(stockAvailable, remaining);
					if (allocated > 0) {
						allocations.add(new Allocation(entry, stock, allocated));
						remainingByStock.put(stock, stockAvailable - allocated);
						quantitiesToDeduct.merge(stock, allocated, Integer::sum);
						remaining -= allocated;
					}
					if (remaining == 0) {
						break;
					}
				}
			}
		}

		quantitiesToDeduct.forEach((stock, quantity) -> {
			stock.setQuantity(stock.getQuantity() - quantity);
			productStockRepository.save(stock);
		});

		for (Allocation allocation : allocations) {
			inventoryMovementRepository.save(InventoryMovementModel.builder()
					.productStock(allocation.stock())
					.type(InventoryMovementType.SALE)
					.quantityDelta(-allocation.quantity())
					.reason("Order purchase")
					.orderId(order.getId())
					.entryId(allocation.entry().getId())
					.createdBy(order.getUser() == null ? null : order.getUser().getUsername())
					.build());
		}
	}

	private record Allocation(EntryModel entry, ProductStockModel stock, int quantity) {
	}
}
