package com.stock.hostel

data class Snack(
    val id: Long = 0,
    val name: String,
    val category: String,
    val quantity: Int,
    val buyPrice: Double,
    val sellPrice: Double,
    val mrp: Double,
    val imageUrl: String? = null
) {
    val profitPerUnit: Double
        get() = sellPrice - buyPrice
}
