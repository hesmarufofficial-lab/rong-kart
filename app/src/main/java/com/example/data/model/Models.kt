package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.math.roundToInt

enum class ProductCategory(val label: String) {
    NEW("New Products"),
    USED("Used Products");

    companion object {
        fun fromRaw(raw: String?): ProductCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NEW
    }
}

enum class CategoryFilter(val label: String) {
    ALL("All"),
    NEW("New Products"),
    USED("Used Products")
}

enum class OrderChannel(val label: String) {
    APP("In-App"),
    WHATSAPP("WhatsApp");

    companion object {
        fun fromRaw(raw: String?): OrderChannel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: APP
    }
}

enum class OrderStatus(val label: String) {
    PENDING("Pending"),
    CONFIRMED("Confirmed"),
    SHIPPED("Shipped"),
    DELIVERED("Delivered"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val category: String = ProductCategory.NEW.name,
    val price: Double = 0.0,
    val discountPrice: Double? = null,
    val photos: List<String> = emptyList(),
    val status: String = "ACTIVE",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: ProductCategory
        get() = ProductCategory.fromRaw(category)

    val hasValidDiscount: Boolean
        get() = discountPrice != null && discountPrice > 0.0 && discountPrice < price

    val effectivePrice: Double
        get() = if (hasValidDiscount) discountPrice!! else price

    val discountPercent: Int
        get() = if (hasValidDiscount && price > 0.0) {
            (((price - discountPrice!!) / price) * 100.0).roundToInt().coerceIn(1, 99)
        } else 0
}

@Keep
@IgnoreExtraProperties
data class CartItem(
    @DocumentId val id: String = "",
    val productId: String = "",
    val productName: String = "",
    val category: String = ProductCategory.NEW.name,
    val unitPrice: Double = 0.0,
    val originalPrice: Double = 0.0,
    val photo: String = "",
    val quantity: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: ProductCategory
        get() = ProductCategory.fromRaw(category)

    val lineTotal: Double
        get() = unitPrice * quantity

    val lineOriginalTotal: Double
        get() = originalPrice * quantity

    val lineSavings: Double
        get() = (lineOriginalTotal - lineTotal).coerceAtLeast(0.0)
}

@Keep
@IgnoreExtraProperties
data class OrderLineItem(
    val productId: String = "",
    val productName: String = "",
    val category: String = ProductCategory.NEW.name,
    val quantity: Long = 1L,
    val unitPrice: Double = 0.0,
    val originalPrice: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class Order(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    val notes: String = "",
    val items: List<OrderLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val totalDiscount: Double = 0.0,
    val totalPrice: Double = 0.0,
    val orderChannel: String = OrderChannel.APP.name,
    val status: String = OrderStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val channelEnum: OrderChannel
        get() = OrderChannel.fromRaw(orderChannel)

    val statusEnum: OrderStatus
        get() = OrderStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class StoreSettings(
    val whatsappNumber: String = "",
    val storeName: String = "Rong Kart",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
