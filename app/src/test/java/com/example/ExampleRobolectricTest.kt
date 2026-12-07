package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Order
import com.example.data.model.OrderChannel
import com.example.data.model.OrderLineItem
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.util.WhatsAppHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Rong Kart", appName)
  }

  @Test
  fun `product discount price calculation is accurate`() {
    val discounted = Product(
      id = "p1",
      name = "Studio Headphones",
      category = ProductCategory.NEW.name,
      price = 100.0,
      discountPrice = 75.0
    )
    assertTrue(discounted.hasValidDiscount)
    assertEquals(75.0, discounted.effectivePrice, 0.001)
    assertEquals(25, discounted.discountPercent)

    val regular = Product(
      id = "p2",
      name = "Used Camera",
      category = ProductCategory.USED.name,
      price = 200.0,
      discountPrice = null
    )
    assertFalse(regular.hasValidDiscount)
    assertEquals(200.0, regular.effectivePrice, 0.001)
    assertEquals(0, regular.discountPercent)
  }

  @Test
  fun `whatsapp order message includes customer details and items`() {
    val order = Order(
      id = "order12345",
      customerName = "Nadia Karim",
      customerPhone = "+8801711223344",
      deliveryAddress = "Road 12, Banani, Dhaka",
      items = listOf(
        OrderLineItem(
          productId = "p1",
          productName = "Studio Headphones",
          category = "NEW",
          quantity = 2L,
          unitPrice = 75.0,
          originalPrice = 100.0
        )
      ),
      subtotal = 200.0,
      totalDiscount = 50.0,
      totalPrice = 150.0,
      orderChannel = OrderChannel.WHATSAPP.name
    )
    val msg = WhatsAppHelper.buildOrderMessage(order, "Rong Kart")
    assertTrue(msg.contains("Rong Kart"))
    assertTrue(msg.contains("Nadia Karim"))
    assertTrue(msg.contains("Road 12, Banani, Dhaka"))
    assertTrue(msg.contains("Studio Headphones"))
  }
}
