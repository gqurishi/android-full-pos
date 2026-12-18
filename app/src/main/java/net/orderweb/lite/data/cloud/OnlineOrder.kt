package net.orderweb.lite.data.cloud

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode

/** An OrderWeb web order (contract version 2), parsed leniently: unknown fields ignored, missing ones allowed. */
data class OnlineOrder(
    val id: String,
    val orderNumber: String,
    val customerName: String,
    val customerPhone: String?,
    val address: String?,
    val orderType: OnlineOrderType,
    val paymentMethod: String,
    val paymentStatus: String,
    val subtotal: BigDecimal,
    val discount: BigDecimal,
    val deliveryFee: BigDecimal,
    val serviceCharge: BigDecimal,
    val cardTips: BigDecimal,
    val total: BigDecimal,
    val specialInstructions: String?,
    val voucherCode: String?,
    val isAdvance: Boolean,
    /** ISO time with offset, or null. */
    val scheduledFor: String?,
    /** ISO UTC time. */
    val createdAt: String,
    val items: List<OnlineOrderItem>,
) {
    val isPaid get() = paymentStatus == "paid"
    val needsPayment get() = paymentStatus == "pending"

    companion object {
        fun parse(o: JSONObject): OnlineOrder = OnlineOrder(
            id = o.getString("id"),
            orderNumber = o.optStringOrNull("order_number") ?: o.getString("id"),
            customerName = o.optStringOrNull("customer_name") ?: "",
            customerPhone = o.optStringOrNull("customer_phone"),
            address = o.optStringOrNull("address"),
            orderType = OnlineOrderType.from(o.optStringOrNull("order_type")),
            paymentMethod = o.optStringOrNull("payment_method") ?: "",
            paymentStatus = o.optStringOrNull("payment_status") ?: "",
            subtotal = o.money("subtotal"),
            discount = o.money("discount_amount"),
            deliveryFee = o.money("delivery_fee"),
            serviceCharge = o.money("service_charge_amount"),
            cardTips = o.money("card_tips"),
            total = o.money("total"),
            specialInstructions = o.optStringOrNull("special_instructions"),
            voucherCode = o.optStringOrNull("voucher_code"),
            isAdvance = o.optBoolean("is_advance", false),
            scheduledFor = o.optStringOrNull("scheduled_for"),
            createdAt = o.optStringOrNull("created_at") ?: "",
            items = (o.optJSONArray("items") ?: JSONArray()).objects().map { OnlineOrderItem.parse(it) },
        )
    }
}

data class OnlineOrderItem(
    val name: String,
    val quantity: Int,
    /** One item, without add-ons. */
    val price: BigDecimal,
    val instructions: String?,
    val addons: List<OnlineAddon>,
) {
    /** (price + add-ons) x quantity, as the guide defines it. */
    val lineTotal: BigDecimal get() = (price + addons.fold(BigDecimal.ZERO) { a, b -> a + b.price }).multiply(BigDecimal(quantity)).setScale(2, RoundingMode.HALF_UP)

    companion object {
        fun parse(o: JSONObject) = OnlineOrderItem(
            name = o.optStringOrNull("display_name") ?: o.optStringOrNull("name") ?: "Item",
            quantity = o.optInt("quantity", 1),
            price = o.numberMoney("price"),
            instructions = o.optStringOrNull("specialInstructions"),
            addons = (o.optJSONArray("selectedAddons") ?: JSONArray()).objects().map {
                OnlineAddon(it.optStringOrNull("name") ?: "", it.numberMoney("price"), it.optInt("quantity", 1), it.optStringOrNull("group_name"))
            },
        )
    }
}

/** [price] is the add-on total for one of the item. */
data class OnlineAddon(val name: String, val price: BigDecimal, val quantity: Int, val group: String?)

enum class OnlineOrderType(val label: String) {
    Collection("Collection"), Delivery("Delivery"), Table("Table"), Other("Online");

    companion object {
        fun from(s: String?) = when (s?.lowercase()) {
            "collection", "pickup" -> Collection
            "delivery" -> Delivery
            "table" -> Table
            else -> Other
        }
    }
}

internal fun JSONObject.optStringOrNull(name: String): String? =
    if (!has(name) || isNull(name)) null else optString(name).takeIf { it.isNotEmpty() }

/** Order totals come as strings ("26.70"). */
internal fun JSONObject.money(name: String): BigDecimal =
    optStringOrNull(name)?.toBigDecimalOrNull()?.setScale(2, RoundingMode.HALF_UP) ?: BigDecimal.ZERO.setScale(2)

/** Item and add-on prices come as numbers (8.5). Read via their text form to avoid float errors. */
internal fun JSONObject.numberMoney(name: String): BigDecimal =
    if (!has(name) || isNull(name)) BigDecimal.ZERO.setScale(2) else (opt(name)?.toString()?.toBigDecimalOrNull() ?: BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
