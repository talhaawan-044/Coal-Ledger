package com.example.awancoalledger.data

import com.google.gson.Gson
import java.math.BigDecimal
import java.math.RoundingMode

/** A transport breakdown belongs to a trip. It is never added to the fuel receipt a second time. */
data class TripCosts(
    val fuel: Double,
    val estimatedFuel: Boolean,
    val tolls: Double? = null,
    val driver: Double = 0.0,
    val handling: Double = 0.0,
    val other: Double = 0.0,
    val revenue: Double? = null,
    val tonnes: Double? = null,
    val outboundKmL: Double? = null,
    val returnKmL: Double? = null,
    val pricePerLiter: Double? = null
) {
    // Sum decimal inputs before rounding so half-cent ties survive addition.
    val total get() = listOfNotNull(fuel, tolls, driver, handling, other)
        .sumOf { BigDecimal.valueOf(it) }.setScale(2, RoundingMode.HALF_UP).toDouble()
    val profit get() = revenue?.let {
        BigDecimal.valueOf(it).subtract(BigDecimal.valueOf(total)).setScale(2, RoundingMode.HALF_UP).toDouble()
    }
    val margin get() = revenue?.takeIf { it > 0 }?.let { (it - total) / it * 100 }
    val costPerTonne get() = tonnes?.takeIf { it > 0 }?.let { total / it }

    fun valid() = listOfNotNull(fuel, tolls, driver, handling, other, revenue).all { it.isFinite() && it >= 0 } &&
        listOfNotNull(tonnes, outboundKmL, returnKmL, pricePerLiter).all { it.isFinite() && it > 0 } &&
        (fuel + (tolls ?: 0.0) + driver + handling + other).isFinite()

    fun encode(): String = gson.toJson(this)

    companion object {
        private val gson = Gson()
        internal fun money(value: Double) = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble()
        fun decode(json: String?): TripCosts? = json?.let {
            runCatching { gson.fromJson(it, TripCosts::class.java)?.takeIf(TripCosts::valid) }.getOrNull()
        }
    }
}
