package com.example.data

import android.content.Context
import com.example.R
import com.example.data.model.CartItem
import com.example.data.model.Order
import com.example.data.model.OrderChannel
import com.example.data.model.OrderLineItem
import com.example.data.model.OrderStatus
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.data.model.StoreSettings
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class RongKartRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val BOOTSTRAPPED_ADMIN_EMAIL = "hesmarufofficial@gmail.com"
        private const val COLLECTION_PRODUCTS = "products"
        private const val COLLECTION_USERS = "users"
        private const val SUBCOLLECTION_CART = "cart"
        private const val COLLECTION_ORDERS = "orders"
        private const val COLLECTION_SETTINGS = "settings"
        private const val DOC_STORE_SETTINGS = "store"
        private const val COLLECTION_ADMINS = "admins"
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google to continue.")
    }

    suspend fun checkIsAdmin(uid: String, email: String?, isEmailVerified: Boolean): Boolean {
        if (uid.isBlank()) return false
        if (isEmailVerified && email?.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = false) == true) {
            return true
        }
        return try {
            val doc = db.collection(COLLECTION_ADMINS).document(uid).get().await()
            doc.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "$COLLECTION_ADMINS/$uid")
            false
        }
    }

    fun observeProducts(): Flow<List<Product>> = flow {
        requireUserId()
        emitAll(
            db.collection(COLLECTION_PRODUCTS)
                .whereEqualTo("status", "ACTIVE")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Product::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, COLLECTION_PRODUCTS)
                    }
                    throw error
                }
        )
    }

    fun observeCart(userId: String): Flow<List<CartItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "$COLLECTION_USERS/$uid/$SUBCOLLECTION_CART"
        emitAll(
            db.collection(COLLECTION_USERS).document(uid).collection(SUBCOLLECTION_CART)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CartItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyOrders(userId: String): Flow<List<Order>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        emitAll(
            db.collection(COLLECTION_ORDERS)
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Order::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, COLLECTION_ORDERS)
                    }
                    throw error
                }
        )
    }

    fun observeAllOrders(): Flow<List<Order>> = flow {
        requireUserId()
        emitAll(
            db.collection(COLLECTION_ORDERS)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Order::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, COLLECTION_ORDERS)
                    }
                    throw error
                }
        )
    }

    fun observeStoreSettings(): Flow<StoreSettings> = flow {
        requireUserId()
        val path = "$COLLECTION_SETTINGS/$DOC_STORE_SETTINGS"
        emitAll(
            db.collection(COLLECTION_SETTINGS).document(DOC_STORE_SETTINGS)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            StoreSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: StoreSettings()
                    } else {
                        StoreSettings()
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveProduct(
        productId: String?,
        name: String,
        description: String,
        category: ProductCategory,
        price: Double,
        discountPrice: Double?,
        photos: List<String>
    ): Result<Unit> {
        val cleanName = name.trim()
        val cleanDescription = description.trim()
        val cleanPhotos = photos.map { it.trim() }.filter { it.isNotEmpty() }.take(4)
        var docPath = COLLECTION_PRODUCTS

        return try {
            val uid = requireUserId()
            require(cleanName.length in 1..120) { "Product name must be 1 to 120 characters." }
            require(cleanDescription.length in 1..2000) { "Description must be 1 to 2000 characters." }
            require(price > 0.0) { "Price must be greater than zero." }
            if (discountPrice != null) {
                require(discountPrice > 0.0 && discountPrice < price) {
                    "Discount price must be greater than 0 and less than regular price."
                }
            }
            require(cleanPhotos.isNotEmpty()) { "Please add at least 1 product photo (up to 4)." }

            if (productId.isNullOrBlank()) {
                val docRef = db.collection(COLLECTION_PRODUCTS).document()
                docPath = docRef.path
                val payload = buildMap<String, Any> {
                    put("name", cleanName)
                    put("description", cleanDescription)
                    put("category", category.name)
                    put("price", price)
                    if (discountPrice != null) {
                        put("discountPrice", discountPrice)
                    }
                    put("photos", cleanPhotos)
                    put("status", "ACTIVE")
                    put("createdBy", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            } else {
                val docRef = db.collection(COLLECTION_PRODUCTS).document(productId)
                docPath = docRef.path
                val updatePayload = mutableMapOf<String, Any>(
                    "name" to cleanName,
                    "description" to cleanDescription,
                    "category" to category.name,
                    "price" to price,
                    "photos" to cleanPhotos,
                    "status" to "ACTIVE",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                updatePayload["discountPrice"] = discountPrice ?: FieldValue.delete()
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (productId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(productId: String): Result<Unit> {
        val docPath = "$COLLECTION_PRODUCTS/$productId"
        return try {
            requireUserId()
            require(productId.isNotBlank()) { "Product ID must not be blank." }
            db.collection(COLLECTION_PRODUCTS).document(productId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addToCart(product: Product): Result<Unit> {
        var docPath = "$COLLECTION_USERS/unauthenticated/$SUBCOLLECTION_CART/${product.id}"
        return try {
            val uid = requireUserId()
            require(product.id.isNotBlank()) { "Product ID is missing." }
            val docRef = db.collection(COLLECTION_USERS).document(uid)
                .collection(SUBCOLLECTION_CART).document(product.id)
            docPath = docRef.path

            val existingSnap = docRef.get().await()
            val primaryPhoto = product.photos.firstOrNull().orEmpty().ifBlank { "art:box" }
            if (existingSnap.exists()) {
                val currentQty = (existingSnap.getLong("quantity") ?: 1L).coerceIn(1L, 99L)
                val nextQty = (currentQty + 1L).coerceAtMost(99L)
                docRef.update(
                    mapOf(
                        "productName" to product.name.take(120),
                        "category" to product.categoryEnum.name,
                        "unitPrice" to product.effectivePrice,
                        "originalPrice" to product.price,
                        "photo" to primaryPhoto,
                        "quantity" to nextQty,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "productId" to product.id,
                        "productName" to product.name.take(120),
                        "category" to product.categoryEnum.name,
                        "unitPrice" to product.effectivePrice,
                        "originalPrice" to product.price,
                        "photo" to primaryPhoto,
                        "quantity" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCartQuantity(productId: String, quantity: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
        var docPath = "$COLLECTION_USERS/${uid ?: "unauthenticated"}/$SUBCOLLECTION_CART/$productId"
        return try {
            val verifiedUid = requireUserId()
            require(productId.isNotBlank()) { "Product ID must not be blank." }
            val docRef = db.collection(COLLECTION_USERS).document(verifiedUid)
                .collection(SUBCOLLECTION_CART).document(productId)
            docPath = docRef.path
            if (quantity <= 0L) {
                docRef.delete().await()
            } else {
                val clamped = quantity.coerceIn(1L, 99L)
                docRef.update(
                    mapOf(
                        "quantity" to clamped,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeFromCart(productId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val docPath = "$COLLECTION_USERS/${uid ?: "unauthenticated"}/$SUBCOLLECTION_CART/$productId"
        return try {
            val verifiedUid = requireUserId()
            require(productId.isNotBlank()) { "Product ID must not be blank." }
            db.collection(COLLECTION_USERS).document(verifiedUid)
                .collection(SUBCOLLECTION_CART).document(productId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun placeOrder(
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        notes: String,
        cartItems: List<CartItem>,
        channel: OrderChannel
    ): Result<Order> {
        var docPath = COLLECTION_ORDERS
        return try {
            val uid = requireUserId()
            val cleanName = customerName.trim()
            val cleanPhone = customerPhone.trim()
            val cleanAddress = deliveryAddress.trim()
            val cleanNotes = notes.trim()

            require(cleanName.length in 2..100) { "Please enter your full name (2-100 characters)." }
            require(cleanPhone.length in 5..30) { "Please enter a valid phone number." }
            require(cleanAddress.length in 5..400) { "Please enter your complete delivery address." }
            require(cleanNotes.length <= 300) { "Delivery notes cannot exceed 300 characters." }
            require(cartItems.isNotEmpty()) { "Your cart is empty." }

            val lineItems = cartItems.take(50).map { item ->
                mapOf(
                    "productId" to item.productId,
                    "productName" to item.productName,
                    "category" to item.categoryEnum.name,
                    "quantity" to item.quantity.coerceIn(1L, 99L),
                    "unitPrice" to item.unitPrice,
                    "originalPrice" to item.originalPrice
                )
            }

            val subtotal = cartItems.sumOf { it.lineOriginalTotal }
            val totalPrice = cartItems.sumOf { it.lineTotal }
            val totalDiscount = (subtotal - totalPrice).coerceAtLeast(0.0)

            val docRef = db.collection(COLLECTION_ORDERS).document()
            docPath = docRef.path
            val userEmail = auth.currentUser?.email?.takeIf { it.isNotBlank() }

            val payload = buildMap<String, Any> {
                put("userId", uid)
                if (!userEmail.isNullOrBlank()) {
                    put("userEmail", userEmail)
                }
                put("customerName", cleanName)
                put("customerPhone", cleanPhone)
                put("deliveryAddress", cleanAddress)
                if (cleanNotes.isNotEmpty()) {
                    put("notes", cleanNotes)
                }
                put("items", lineItems)
                put("subtotal", subtotal)
                put("totalDiscount", totalDiscount)
                put("totalPrice", totalPrice)
                put("orderChannel", channel.name)
                put("status", OrderStatus.PENDING.name)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }

            val batch = db.batch()
            batch.set(docRef, payload)
            cartItems.forEach { item ->
                val cartRef = db.collection(COLLECTION_USERS).document(uid)
                    .collection(SUBCOLLECTION_CART).document(item.productId)
                batch.delete(cartRef)
            }
            batch.commit().await()

            val createdOrder = Order(
                id = docRef.id,
                userId = uid,
                userEmail = userEmail.orEmpty(),
                customerName = cleanName,
                customerPhone = cleanPhone,
                deliveryAddress = cleanAddress,
                notes = cleanNotes,
                items = cartItems.take(50).map {
                    OrderLineItem(
                        productId = it.productId,
                        productName = it.productName,
                        category = it.categoryEnum.name,
                        quantity = it.quantity,
                        unitPrice = it.unitPrice,
                        originalPrice = it.originalPrice
                    )
                },
                subtotal = subtotal,
                totalDiscount = totalDiscount,
                totalPrice = totalPrice,
                orderChannel = channel.name,
                status = OrderStatus.PENDING.name,
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            Result.success(createdOrder)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateOrderStatus(orderId: String, status: OrderStatus): Result<Unit> {
        val docPath = "$COLLECTION_ORDERS/$orderId"
        return try {
            requireUserId()
            require(orderId.isNotBlank()) { "Order ID must not be blank." }
            db.collection(COLLECTION_ORDERS).document(orderId).update(
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveStoreSettings(whatsappNumber: String, storeName: String): Result<Unit> {
        val docPath = "$COLLECTION_SETTINGS/$DOC_STORE_SETTINGS"
        return try {
            requireUserId()
            val cleanNumber = whatsappNumber.trim()
            val cleanStoreName = storeName.trim().ifBlank { "Rong Kart" }
            require(cleanNumber.length <= 30) { "WhatsApp number is too long." }
            require(cleanStoreName.length in 1..80) { "Store name must be 1 to 80 characters." }
            db.collection(COLLECTION_SETTINGS).document(DOC_STORE_SETTINGS).set(
                mapOf(
                    "whatsappNumber" to cleanNumber,
                    "storeName" to cleanStoreName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun seedStarterCatalog(): Result<Int> {
        return try {
            val uid = requireUserId()
            val starterProducts = listOf(
                mapOf(
                    "name" to "Rong Studio ANC Headphones",
                    "description" to "Brand new wireless active noise-cancelling over-ear headphones with 40h battery life, USB-C fast charge, and plush memory foam cushions.",
                    "category" to ProductCategory.NEW.name,
                    "price" to 129.0,
                    "discountPrice" to 89.0,
                    "photos" to listOf("art:headphones_1", "art:headphones_2", "art:headphones_3", "art:headphones_4"),
                    "status" to "ACTIVE",
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                mapOf(
                    "name" to "Prism Color Run Sneakers",
                    "description" to "Lightweight breathable mesh running sneakers in signature Rong Kart coral, teal, and marigold colorway. Brand new in sealed box.",
                    "category" to ProductCategory.NEW.name,
                    "price" to 95.0,
                    "discountPrice" to 69.0,
                    "photos" to listOf("art:sneakers_1", "art:sneakers_2", "art:sneakers_3", "art:sneakers_4"),
                    "status" to "ACTIVE",
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                mapOf(
                    "name" to "Classic Rangefinder Camera (Pre-Loved)",
                    "description" to "Gently used silver-and-leather rangefinder digital camera. Clean glass lens, shutter count under 3,200, includes strap and charger.",
                    "category" to ProductCategory.USED.name,
                    "price" to 420.0,
                    "discountPrice" to 315.0,
                    "photos" to listOf("art:camera_1", "art:camera_2", "art:camera_3", "art:camera_4"),
                    "status" to "ACTIVE",
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                mapOf(
                    "name" to "Mechanical Creator Keyboard (Refurbished)",
                    "description" to "Pre-owned 75% hot-swappable aluminum mechanical keyboard with tactile switches and RGB backlight. Fully tested and sanitized.",
                    "category" to ProductCategory.USED.name,
                    "price" to 110.0,
                    "discountPrice" to 74.0,
                    "photos" to listOf("art:keyboard_1", "art:keyboard_2", "art:keyboard_3", "art:keyboard_4"),
                    "status" to "ACTIVE",
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val batch = db.batch()
            starterProducts.forEach { productMap ->
                val ref = db.collection(COLLECTION_PRODUCTS).document()
                batch.set(ref, productMap)
            }
            batch.commit().await()
            Result.success(starterProducts.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, COLLECTION_PRODUCTS)
            Result.failure(e)
        }
    }
}
