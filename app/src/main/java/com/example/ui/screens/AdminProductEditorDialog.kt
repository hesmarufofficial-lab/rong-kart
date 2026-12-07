package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.ui.components.ProductPhoto
import com.example.util.ImageCompressor
import kotlinx.coroutines.launch

@Composable
fun AdminProductEditorDialog(
    initialProduct: Product?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        productId: String?,
        name: String,
        description: String,
        category: ProductCategory,
        price: Double,
        discountPrice: Double?,
        photos: List<String>
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember(initialProduct) { mutableStateOf(initialProduct?.name.orEmpty()) }
    var description by remember(initialProduct) { mutableStateOf(initialProduct?.description.orEmpty()) }
    var category by remember(initialProduct) {
        mutableStateOf(initialProduct?.categoryEnum ?: ProductCategory.NEW)
    }
    var priceText by remember(initialProduct) {
        mutableStateOf(initialProduct?.price?.takeIf { it > 0.0 }?.toString().orEmpty())
    }
    var discountText by remember(initialProduct) {
        mutableStateOf(initialProduct?.discountPrice?.toString().orEmpty())
    }

    val photoSlots = remember(initialProduct) {
        val list = mutableStateListOf("", "", "", "")
        initialProduct?.photos?.take(4)?.forEachIndexed { idx, value ->
            list[idx] = value
        }
        list
    }

    var isProcessingImages by remember { mutableStateOf(false) }
    var activeUrlSlot by remember { mutableIntStateOf(-1) }
    var urlInput by remember { mutableStateOf("") }
    var activeSingleSlot by remember { mutableIntStateOf(0) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val multiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isProcessingImages = true
                uris.take(4).forEachIndexed { idx, uri ->
                    val encoded = ImageCompressor.compressUriToDataUri(context, uri)
                    if (encoded != null) {
                        photoSlots[idx] = encoded
                    }
                }
                isProcessingImages = false
            }
        }
    }

    val singlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && activeSingleSlot in 0..3) {
            scope.launch {
                isProcessingImages = true
                val encoded = ImageCompressor.compressUriToDataUri(context, uri)
                if (encoded != null) {
                    photoSlots[activeSingleSlot] = encoded
                } else {
                    errorText = "Could not compress selected image."
                }
                isProcessingImages = false
            }
        }
    }

    if (activeUrlSlot in 0..3) {
        AlertDialog(
            onDismissRequest = { activeUrlSlot = -1 },
            title = { Text("Photo ${activeUrlSlot + 1} URL") },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Image URL (https://...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = urlInput.trim()
                    if (trimmed.isNotEmpty()) {
                        photoSlots[activeUrlSlot] = trimmed
                    }
                    activeUrlSlot = -1
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeUrlSlot = -1 }) {
                    Text("Cancel")
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initialProduct == null) "Add New Product" else "Edit Product",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorText = null
                    },
                    label = { Text("Product Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_product_name_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = {
                        description = it
                        errorText = null
                    },
                    label = { Text("Description *") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_product_desc_input")
                )

                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProductCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) },
                            modifier = Modifier.testTag("admin_cat_${cat.name.lowercase()}")
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = {
                            priceText = it
                            errorText = null
                        },
                        label = { Text("Regular Price *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_product_price_input")
                    )
                    OutlinedTextField(
                        value = discountText,
                        onValueChange = {
                            discountText = it
                            errorText = null
                        },
                        label = { Text("Discount Price") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_product_discount_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Product Photos (4 Slots)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedButton(
                        onClick = {
                            multiPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isProcessingImages
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Collections,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick up to 4")
                    }
                }

                if (isProcessingImages) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Optimizing photos...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    photoSlots.forEachIndexed { index, value ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable {
                                        activeSingleSlot = index
                                        singlePickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                            ) {
                                if (value.isBlank()) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(
                                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                                contentDescription = "Pick photo ${index + 1}",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "#${index + 1}",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                } else {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        ProductPhoto(
                                            source = value,
                                            contentDescription = "Slot ${index + 1}",
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Surface(
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(22.dp)
                                                .clickable { photoSlots[index] = "" }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Clear photo ${index + 1}",
                                                modifier = Modifier.padding(3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            TextButton(
                                onClick = {
                                    urlInput = if (value.startsWith("http")) value else ""
                                    activeUrlSlot = index
                                },
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("URL", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                TextButton(
                    onClick = {
                        val slug = when (category) {
                            ProductCategory.NEW -> "headphones"
                            ProductCategory.USED -> "camera"
                        }
                        for (i in 0..3) {
                            if (photoSlots[i].isBlank()) {
                                photoSlots[i] = "art:${slug}_${i + 1}"
                            }
                        }
                    }
                ) {
                    Text("Fill empty slots with studio placeholder art")
                }

                if (!errorText.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorText.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val cleanName = name.trim()
                            val cleanDesc = description.trim()
                            val price = priceText.trim().toDoubleOrNull()
                            val discount = discountText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
                            val filledPhotos = photoSlots.map { it.trim() }.filter { it.isNotEmpty() }

                            val err = when {
                                cleanName.isEmpty() -> "Enter a product name."
                                cleanDesc.isEmpty() -> "Enter a product description."
                                price == null || price <= 0.0 -> "Enter a valid regular price > 0."
                                discountText.trim().isNotEmpty() && (discount == null || discount <= 0.0 || discount >= price) ->
                                    "Discount price must be > 0 and less than regular price."
                                filledPhotos.isEmpty() -> "Add at least 1 product photo (up to 4)."
                                else -> null
                            }

                            if (err != null) {
                                errorText = err
                            } else {
                                onSave(
                                    initialProduct?.id,
                                    cleanName,
                                    cleanDesc,
                                    category,
                                    price!!,
                                    discount,
                                    filledPhotos
                                )
                            }
                        },
                        enabled = !isBusy && !isProcessingImages,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_save_product_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(if (initialProduct == null) "Publish Product" else "Save Changes")
                        }
                    }
                }
            }
        }
    }
}
