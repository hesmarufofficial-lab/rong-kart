package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.OrderChannel
import com.example.data.model.OrderStatus
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.DiscountBadgeRed
import com.example.ui.theme.MarigoldContainer
import com.example.ui.theme.OnCoralContainer
import com.example.ui.theme.OnMarigoldContainer
import com.example.ui.theme.OnTealContainer
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TealSecondary
import com.example.ui.theme.WhatsAppGreen
import com.example.util.PriceFormatter

@Composable
fun RongKartBrandHeader(
    storeName: String = "Rong Kart",
    subtitle: String = "Vibrant New & Pre-Loved Finds",
    modifier: Modifier = Modifier,
    trailingContent: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = CircleShape,
                tonalElevation = 2.dp,
                shadowElevation = 2.dp,
                color = Color.White,
                modifier = Modifier.size(44.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_rongkart_logo),
                    contentDescription = "Rong Kart Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = storeName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingContent()
        }
    }
}

@Composable
fun CategoryPill(
    category: ProductCategory,
    modifier: Modifier = Modifier
) {
    val isNew = category == ProductCategory.NEW
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = if (isNew) MarigoldContainer else TealContainer
    ) {
        Text(
            text = if (isNew) "NEW" else "USED",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isNew) OnMarigoldContainer else OnTealContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun DiscountPercentBadge(
    percent: Int,
    modifier: Modifier = Modifier
) {
    if (percent <= 0) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = DiscountBadgeRed
    ) {
        Text(
            text = "-$percent%",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun ProductPriceDisplay(
    product: Product,
    large: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = PriceFormatter.format(product.effectivePrice),
            style = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        if (product.hasValidDiscount) {
            Text(
                text = PriceFormatter.format(product.price),
                style = if (large) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textDecoration = TextDecoration.LineThrough
            )
        }
    }
}

@Composable
fun OrderStatusPill(
    status: OrderStatus,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (status) {
        OrderStatus.PENDING -> MarigoldContainer to OnMarigoldContainer
        OrderStatus.CONFIRMED -> TealContainer to OnTealContainer
        OrderStatus.SHIPPED -> CoralContainer to OnCoralContainer
        OrderStatus.DELIVERED -> Color(0xFFDCFCE7) to Color(0xFF14532D)
        OrderStatus.CANCELLED -> Color(0xFFFEE2E2) to Color(0xFF7F1D1D)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun OrderChannelPill(
    channel: OrderChannel,
    modifier: Modifier = Modifier
) {
    val isWhatsApp = channel == OrderChannel.WHATSAPP
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = if (isWhatsApp) WhatsAppGreen.copy(alpha = 0.14f) else TealSecondary.copy(alpha = 0.14f)
    ) {
        Text(
            text = channel.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isWhatsApp) WhatsAppGreen else TealSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
