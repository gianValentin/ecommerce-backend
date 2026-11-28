package com.app.core.entity.model;

import java.util.Date;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "inventory_movement")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(of = "id")
public class InventoryMovementModel {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "product_stock_id", nullable = false)
	private ProductStockModel productStock;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private InventoryMovementType type;

	@Column(name = "quantity_delta", nullable = false)
	private Integer quantityDelta;

	@Column(nullable = false, length = 255)
	private String reason;

	@Column(name = "order_id")
	private UUID orderId;

	@Column(name = "entry_id")
	private Long entryId;

	@Column(name = "created_by", length = 120)
	private String createdBy;

	@Column(name = "created_at", nullable = false)
	private Date createdAt;

	@PrePersist
	private void prePersist() {
		if (createdAt == null) {
			createdAt = new Date();
		}
	}
}
