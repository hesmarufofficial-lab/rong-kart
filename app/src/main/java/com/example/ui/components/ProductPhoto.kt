package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R

@Composable
fun ProductPhoto(
    source: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val trimmed = source.trim()
    when {
        trimmed.startsWith("data:image", ignoreCase = true) -> {
            val bitmap: ImageBitmap? = remember(trimmed) {
                decodeBase64Image(trimmed)
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = contentDescription,
                    modifier = modifier,
                    contentScale = contentScale
                )
            } else {
                ArtworkProductPhoto(slug = "fallback", contentDescription = contentDescription, modifier = modifier)
            }
        }
        trimmed.startsWith("art:", ignoreCase = true) -> {
            ArtworkProductPhoto(
                slug = trimmed.removePrefix("art:"),
                contentDescription = contentDescription,
                modifier = modifier
            )
        }
        trimmed.startsWith("res:", ignoreCase = true) -> {
            val resId = when (trimmed.removePrefix("res:")) {
                "img_hero_banner" -> R.drawable.img_hero_banner
                "img_rongkart_logo" -> R.drawable.img_rongkart_logo
                "img_empty_cart" -> R.drawable.img_empty_cart
                else -> R.drawable.img_hero_banner
            }
            Image(
                painter = painterResource(id = resId),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        }
        trimmed.isNotEmpty() -> {
            val context = LocalContext.current
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(trimmed)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale,
                placeholder = painterResource(id = R.drawable.img_hero_banner),
                error = painterResource(id = R.drawable.img_hero_banner)
            )
        }
        else -> {
            ArtworkProductPhoto(slug = "fallback", contentDescription = contentDescription, modifier = modifier)
        }
    }
}

private fun decodeBase64Image(dataUri: String): ImageBitmap? {
    return try {
        val commaIndex = dataUri.indexOf(',')
        if (commaIndex == -1) return null
        val base64Part = dataUri.substring(commaIndex + 1)
        val bytes = Base64.decode(base64Part, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun ArtworkProductPhoto(
    slug: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val parts = slug.split("_")
    val itemType = parts.firstOrNull().orEmpty()
    val angleIndex = parts.getOrNull(1)?.toIntOrNull() ?: 1

    val (colors, icon, angleLabel) = remember(slug) {
        val basePalette = when (itemType) {
            "headphones" -> listOf(Color(0xFFFF6B35), Color(0xFFFFA552))
            "sneakers" -> listOf(Color(0xFF0096A6), Color(0xFF48CAE4))
            "camera" -> listOf(Color(0xFF2B2D42), Color(0xFF5C677D))
            "keyboard" -> listOf(Color(0xFF7209B7), Color(0xFFB5179E))
            else -> listOf(Color(0xFFFF521B), Color(0xFFF59E0B))
        }
        val rotatedPalette = when (angleIndex) {
            2 -> listOf(basePalette[1], basePalette[0])
            3 -> listOf(basePalette[0].copy(alpha = 0.85f), Color(0xFF0096A6))
            4 -> listOf(Color(0xFFF59E0B), basePalette[0])
            else -> basePalette
        }
        val vec: ImageVector = when (itemType) {
            "headphones" -> Icons.Rounded.Headphones
            "sneakers" -> Icons.AutoMirrored.Rounded.DirectionsRun
            "camera" -> Icons.Rounded.CameraAlt
            "keyboard" -> Icons.Rounded.Keyboard
            "box" -> Icons.Rounded.Inventory2
            else -> Icons.Rounded.ShoppingBag
        }
        val label = when (angleIndex) {
            1 -> "Front View"
            2 -> "Side Profile"
            3 -> "Close-Up Detail"
            4 -> "Box & Accessories"
            else -> "Rong Kart"
        }
        Triple(rotatedPalette, vec, label)
    }

    Box(
        modifier = modifier
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(52.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = Color.Black.copy(alpha = 0.22f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = angleLabel,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
