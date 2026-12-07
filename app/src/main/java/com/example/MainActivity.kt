package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.attemptAutoSignIn
import com.example.data.RongKartRepository
import com.example.data.model.Product
import com.example.data.model.UiState
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CartScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OrdersScreen
import com.example.ui.screens.ProductDetailScreen
import com.example.ui.theme.RongKartTheme
import com.example.util.WhatsAppHelper
import com.example.viewmodel.StoreEvent
import com.example.viewmodel.StoreViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTagName: String
) {
    HOME("Shop", Icons.Rounded.Storefront, Icons.Outlined.Storefront, "nav_home"),
    CART("Cart", Icons.Rounded.ShoppingCart, Icons.Outlined.ShoppingCart, "nav_cart"),
    ORDERS("Orders", Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong, "nav_orders"),
    ADMIN("Admin", Icons.Rounded.AdminPanelSettings, Icons.Outlined.AdminPanelSettings, "nav_admin")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RongKartTheme {
                RongKartAppRoot()
            }
        }
    }
}

@Composable
fun RongKartAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: StoreViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        StoreViewModel(
                            repository = RongKartRepository(db),
                            currentUserId = uid,
                            currentUserEmail = user.email,
                            isEmailVerified = user.isEmailVerified
                        )
                    }
                }
            )
            RongKartAuthenticatedShell(
                viewModel = viewModel,
                userDisplayName = user.displayName.orEmpty(),
                userEmail = user.email
            )
        }
    }
}

@Composable
private fun RongKartAuthenticatedShell(
    viewModel: StoreViewModel,
    userDisplayName: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val productsState by viewModel.productsState.collectAsStateWithLifecycle()
    val filteredProductsState by viewModel.filteredProductsState.collectAsStateWithLifecycle()
    val cartState by viewModel.cartState.collectAsStateWithLifecycle()
    val myOrdersState by viewModel.myOrdersState.collectAsStateWithLifecycle()
    val allOrdersState by viewModel.allOrdersState.collectAsStateWithLifecycle()
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val categoryFilter by viewModel.categoryFilter.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var selectedProductId by rememberSaveable { mutableStateOf<String?>(null) }

    val allProducts = (productsState as? UiState.Success)?.data.orEmpty()
    val cartItems = (cartState as? UiState.Success)?.data.orEmpty()
    val cartCount = cartItems.sumOf { it.quantity }.toInt()
    val selectedProduct: Product? = selectedProductId?.let { id -> allProducts.firstOrNull { it.id == id } }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is StoreEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                is StoreEvent.LaunchWhatsAppOrder -> {
                    val launched = WhatsAppHelper.openWhatsAppOrder(
                        context = context,
                        order = event.order,
                        merchantNumber = event.merchantNumber,
                        storeName = event.storeName
                    )
                    if (!launched) {
                        snackbarHostState.showSnackbar("Order saved! No WhatsApp or browser app found.")
                    }
                }
                is StoreEvent.OrderPlaced -> {
                    currentTab = MainTab.ORDERS
                    snackbarHostState.showSnackbar(
                        if (event.viaWhatsApp) "Order recorded & opening WhatsApp..."
                        else "Order placed successfully!"
                    )
                }
            }
        }
    }

    if (selectedProduct != null) {
        val qtyInCart = cartItems.firstOrNull { it.productId == selectedProduct.id }?.quantity ?: 0L
        ProductDetailScreen(
            product = selectedProduct,
            quantityInCart = qtyInCart,
            onBack = { selectedProductId = null },
            onAddToCart = { viewModel.addToCart(selectedProduct) },
            onGoToCart = {
                selectedProductId = null
                currentTab = MainTab.CART
            }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIcon(tab = tab, selected = selected, cartCount = cartCount)
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTagName)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIcon(tab = tab, selected = selected, cartCount = cartCount)
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTagName)
                            )
                        }
                    }
                }

                when (currentTab) {
                    MainTab.HOME -> {
                        HomeScreen(
                            storeName = storeSettings.storeName.ifBlank { "Rong Kart" },
                            productsState = filteredProductsState,
                            allProductsCount = allProducts.size,
                            searchQuery = searchQuery,
                            categoryFilter = categoryFilter,
                            cartCount = cartCount,
                            isAdmin = isAdmin,
                            onSearchQueryChange = viewModel::onSearchQueryChanged,
                            onCategorySelected = viewModel::onCategoryFilterSelected,
                            onProductClick = { product -> selectedProductId = product.id },
                            onAddToCart = viewModel::addToCart,
                            onOpenCart = { currentTab = MainTab.CART },
                            onOpenAdmin = { currentTab = MainTab.ADMIN },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    MainTab.CART -> {
                        CartScreen(
                            storeName = storeSettings.storeName.ifBlank { "Rong Kart" },
                            cartState = cartState,
                            defaultCustomerName = userDisplayName,
                            isBusy = isBusy,
                            onUpdateQuantity = viewModel::updateCartQuantity,
                            onRemoveItem = viewModel::removeFromCart,
                            onPlaceOrder = viewModel::submitOrder,
                            onBrowseProducts = { currentTab = MainTab.HOME },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    MainTab.ORDERS -> {
                        OrdersScreen(
                            ordersState = myOrdersState,
                            onResendWhatsApp = { order ->
                                WhatsAppHelper.openWhatsAppOrder(
                                    context = context,
                                    order = order,
                                    merchantNumber = storeSettings.whatsappNumber,
                                    storeName = storeSettings.storeName.ifBlank { "Rong Kart" }
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    MainTab.ADMIN -> {
                        AdminScreen(
                            currentUserEmail = userEmail,
                            isAdmin = isAdmin,
                            isBusy = isBusy,
                            productsState = productsState,
                            allOrdersState = allOrdersState,
                            storeSettings = storeSettings,
                            onAdminAuthChanged = { viewModel.refreshAdminStatus() },
                            onSaveProduct = viewModel::saveProduct,
                            onDeleteProduct = viewModel::deleteProduct,
                            onSeedStarterCatalog = viewModel::seedStarterCatalog,
                            onUpdateOrderStatus = viewModel::updateOrderStatus,
                            onSaveStoreSettings = viewModel::saveStoreSettings,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(
    tab: MainTab,
    selected: Boolean,
    cartCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab == MainTab.CART && cartCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(text = cartCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}
