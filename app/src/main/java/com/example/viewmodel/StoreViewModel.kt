package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RongKartRepository
import com.example.data.model.CartItem
import com.example.data.model.CategoryFilter
import com.example.data.model.Order
import com.example.data.model.OrderChannel
import com.example.data.model.OrderStatus
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.data.model.StoreSettings
import com.example.data.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface StoreEvent {
    data class ShowMessage(val message: String) : StoreEvent
    data class LaunchWhatsAppOrder(val order: Order, val merchantNumber: String, val storeName: String) : StoreEvent
    data class OrderPlaced(val orderId: String, val viaWhatsApp: Boolean) : StoreEvent
}

class StoreViewModel(
    private val repository: RongKartRepository,
    private val currentUserId: String,
    private val currentUserEmail: String?,
    private val isEmailVerified: Boolean
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _categoryFilter = MutableStateFlow(CategoryFilter.ALL)
    val categoryFilter: StateFlow<CategoryFilter> = _categoryFilter.asStateFlow()

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<StoreEvent>()
    val events: SharedFlow<StoreEvent> = _events.asSharedFlow()

    val productsState: StateFlow<UiState<List<Product>>> =
        repository.observeProducts()
            .asUiState("Failed to load products")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val filteredProductsState: StateFlow<UiState<List<Product>>> =
        combine(productsState, _searchQuery, _categoryFilter) { state, query, category ->
            when (state) {
                is UiState.Loading -> UiState.Loading
                is UiState.Error -> state
                is UiState.Success -> {
                    val q = query.trim()
                    val filtered = state.data.filter { product ->
                        val matchesCategory = when (category) {
                            CategoryFilter.ALL -> true
                            CategoryFilter.NEW -> product.categoryEnum == ProductCategory.NEW
                            CategoryFilter.USED -> product.categoryEnum == ProductCategory.USED
                        }
                        val matchesQuery = q.isEmpty() ||
                            product.name.contains(q, ignoreCase = true) ||
                            product.description.contains(q, ignoreCase = true)
                        matchesCategory && matchesQuery
                    }
                    UiState.Success(filtered)
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val cartState: StateFlow<UiState<List<CartItem>>> =
        repository.observeCart(currentUserId)
            .asUiState("Failed to load cart")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val myOrdersState: StateFlow<UiState<List<Order>>> =
        repository.observeMyOrders(currentUserId)
            .asUiState("Failed to load your orders")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val allOrdersState: StateFlow<UiState<List<Order>>> =
        _isAdmin.flatMapLatest { admin ->
            if (admin) {
                repository.observeAllOrders().asUiState("Failed to load customer orders")
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val storeSettings: StateFlow<StoreSettings> =
        repository.observeStoreSettings()
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing store settings", firestoreError ?: error)
                emit(StoreSettings())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = StoreSettings()
            )

    init {
        refreshAdminStatus()
    }

    fun refreshAdminStatus() {
        viewModelScope.launch {
            _isAdmin.value = repository.checkIsAdmin(
                uid = currentUserId,
                email = currentUserEmail,
                isEmailVerified = isEmailVerified
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun onCategoryFilterSelected(filter: CategoryFilter) {
        _categoryFilter.value = filter
    }

    fun addToCart(product: Product) {
        viewModelScope.launch {
            repository.addToCart(product)
                .onSuccess {
                    _events.emit(StoreEvent.ShowMessage("${product.name} added to cart"))
                }
                .onFailure { error ->
                    _events.emit(StoreEvent.ShowMessage(error.localizedMessage ?: "Could not add to cart"))
                }
        }
    }

    fun updateCartQuantity(productId: String, quantity: Long) {
        viewModelScope.launch {
            repository.updateCartQuantity(productId, quantity)
                .onFailure { error ->
                    _events.emit(StoreEvent.ShowMessage(error.localizedMessage ?: "Could not update quantity"))
                }
        }
    }

    fun removeFromCart(productId: String) {
        viewModelScope.launch {
            repository.removeFromCart(productId)
                .onFailure { error ->
                    _events.emit(StoreEvent.ShowMessage(error.localizedMessage ?: "Could not remove item"))
                }
        }
    }

    fun submitOrder(
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        notes: String,
        cartItems: List<CartItem>,
        channel: OrderChannel
    ) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.placeOrder(
                customerName = customerName,
                customerPhone = customerPhone,
                deliveryAddress = deliveryAddress,
                notes = notes,
                cartItems = cartItems,
                channel = channel
            )
            _isBusy.value = false
            result.onSuccess { createdOrder ->
                if (channel == OrderChannel.WHATSAPP) {
                    val settings = storeSettings.value
                    _events.emit(
                        StoreEvent.LaunchWhatsAppOrder(
                            order = createdOrder,
                            merchantNumber = settings.whatsappNumber,
                            storeName = settings.storeName
                        )
                    )
                }
                _events.emit(
                    StoreEvent.OrderPlaced(
                        orderId = createdOrder.id,
                        viaWhatsApp = channel == OrderChannel.WHATSAPP
                    )
                )
            }.onFailure { error ->
                _events.emit(StoreEvent.ShowMessage(error.localizedMessage ?: "Could not place order"))
            }
        }
    }

    fun saveProduct(
        productId: String?,
        name: String,
        description: String,
        category: ProductCategory,
        price: Double,
        discountPrice: Double?,
        photos: List<String>,
        onSuccess: () -> Unit
    ) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveProduct(
                productId = productId,
                name = name,
                description = description,
                category = category,
                price = price,
                discountPrice = discountPrice,
                photos = photos
            )
            _isBusy.value = false
            result.onSuccess {
                _events.emit(
                    StoreEvent.ShowMessage(
                        if (productId == null) "Product published to Rong Kart" else "Product updated"
                    )
                )
                onSuccess()
            }.onFailure { error ->
                _events.emit(StoreEvent.ShowMessage(error.localizedMessage ?: "Failed to save product"))
            }
        }
    }

    fun deleteProduct(product: Product) {
        viewModelScope.launch {
            repository.deleteProduct(product.id)
                .onSuccess {
                    _events.emit(StoreEvent.ShowMessage("Deleted ${product.name}"))
                }
                .onFailure { error ->
                    _events.emit(StoreEvent.ShowMessage(error.localizedMessage ?: "Failed to delete product"))
                }
        }
    }

    fun updateOrderStatus(orderId: String, status: OrderStatus) {
        viewModelScope.launch {
            repository.updateOrderStatus(orderId, status)
                .onSuccess {
                    _events.emit(StoreEvent.ShowMessage("Order updated to ${status.label}"))
                }
                .onFailure { error ->
                    _events.emit(StoreEvent.ShowMessage(error.localizedMessage ?: "Failed to update status"))
                }
        }
    }

    fun saveStoreSettings(whatsappNumber: String, storeName: String) {
        viewModelScope.launch {
            repository.saveStoreSettings(whatsappNumber, storeName)
                .onSuccess {
                    _events.emit(StoreEvent.ShowMessage("Store settings saved"))
                }
                .onFailure { error ->
                    _events.emit(StoreEvent.ShowMessage(error.localizedMessage ?: "Failed to save settings"))
                }
        }
    }

    fun seedStarterCatalog() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.seedStarterCatalog()
                .onSuccess { count ->
                    _events.emit(StoreEvent.ShowMessage("Added $count starter products with 4 photos each"))
                }
                .onFailure { error ->
                    _events.emit(StoreEvent.ShowMessage(error.localizedMessage ?: "Failed to add starter catalog"))
                }
            _isBusy.value = false
        }
    }

    private fun <T> Flow<T>.asUiState(fallbackError: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackError, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: fallbackError))
            }

    private companion object {
        const val TAG = "StoreVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
