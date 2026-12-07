package com.gzesl.masareef.data.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

enum class ExpenseCategory(
    val arabicLabel: String,
    val icon: ImageVector,
    val accentHex: Long
) {
    GROCERIES("مقاضي", Icons.Rounded.ShoppingCart, 0xFF10B981),
    DINING_COFFEE("مطاعم وقهوة", Icons.Rounded.Restaurant, 0xFFF59E0B),
    FUEL_CAR("بنزين وسيارة", Icons.Rounded.LocalGasStation, 0xFF38BDF8),
    PHARMACY("صيدلية", Icons.Rounded.LocalPharmacy, 0xFFF43F5E),
    OBLIGATIONS("التزامات", Icons.Rounded.AccountBalanceWallet, 0xFFA78BFA),
    SHOPPING("تسوق", Icons.Rounded.ShoppingBag, 0xFFFB7185),
    OTHER("أخرى", Icons.Rounded.Category, 0xFF94A3B8);

    val accentColor: Color
        get() = Color(accentHex)

    companion object {
        fun fromNameOrLabel(value: String): ExpenseCategory {
            return entries.firstOrNull {
                it.name.equals(value, ignoreCase = true) || it.arabicLabel == value
            } ?: OTHER
        }
    }
}
