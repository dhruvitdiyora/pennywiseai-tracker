package com.pennywiseai.tracker.domain.rewards

/**
 * Turns what PennyWise knows about a transaction (app category, merchant
 * name, SMS wording) into the catalog's vocabulary. Pure functions.
 */
object RewardSignals {

    /** Lower-case, alphanumerics and single spaces only: the key for reward hints. */
    fun normalizeMerchant(name: String): String =
        name.lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    /**
     * Catalog categories a transaction belongs to. "Others" and unknown app
     * categories map to nothing, so the catalog's catch-all `other` never
     * matches or excludes on its own.
     */
    fun catalogCategories(appCategory: String, merchant: String, text: String = ""): Set<String> {
        val out = mutableSetOf<String>()
        when (appCategory.trim().lowercase()) {
            "food & dining", "food", "dining", "restaurants" -> out += "dining"
            "groceries", "grocery" -> out += "groceries"
            "travel" -> out += "travel"
            "bills & utilities", "utilities", "bills", "mobile" -> out += "utilities"
            "entertainment" -> out += "entertainment"
            "insurance" -> out += "insurance"
            "education" -> out += "education"
            "fuel" -> out += "fuel"
            "rent" -> out += "rent"
        }
        val haystack = " ${normalizeMerchant(merchant)} ${normalizeMerchant(text)} "
        KEYWORD_CATEGORIES.forEach { (category, words) ->
            if (words.any { haystack.contains(" $it ") || (it.length > 5 && haystack.contains(it)) }) {
                out += category
            }
        }
        return out
    }

    /**
     * The channel the bank states in the SMS, or null. Only wording that
     * names the channel counts; a merchant-based guess is [inferChannel].
     */
    fun detectChannel(smsBody: String?): RewardChannel? {
        val text = smsBody?.lowercase() ?: return null
        return when {
            UPI.containsMatchIn(text) -> RewardChannel.UPI
            CONTACTLESS.containsMatchIn(text) -> RewardChannel.CONTACTLESS
            ONLINE.containsMatchIn(text) -> RewardChannel.ONLINE
            OFFLINE.containsMatchIn(text) -> RewardChannel.OFFLINE
            else -> null
        }
    }

    /** A guess from a merchant that only sells online. Shown as *Likely*. */
    fun inferChannel(merchant: String): RewardChannel? {
        val name = " ${normalizeMerchant(merchant)} "
        return if (ONLINE_MERCHANTS.any { name.contains(" $it ") }) RewardChannel.ONLINE else null
    }

    /** Money back on a card for an earlier spend, as opposed to a bill payment. */
    fun looksLikeRefund(merchant: String, text: String?): Boolean {
        val haystack = "${merchant.lowercase()} ${text?.lowercase().orEmpty()}"
        return REFUND.containsMatchIn(haystack)
    }

    private val UPI = Regex("\\bupi\\b")
    private val CONTACTLESS = Regex("\\b(contactless|tap (and|&|n) pay|nfc)\\b")
    private val ONLINE = Regex("\\b(online|e-?com(merce)?|card not present|internet (purchase|transaction))\\b")
    private val OFFLINE = Regex("\\b(pos|point of sale|swipe[d]?|card present)\\b")
    private val REFUND = Regex("\\b(refund(ed)?|reversal|reversed|chargeback)\\b")

    private val KEYWORD_CATEGORIES: Map<String, List<String>> = mapOf(
        "fuel" to listOf("fuel", "petrol", "petroleum", "hpcl", "bpcl", "iocl", "indian oil", "indianoil", "filling station"),
        "rent" to listOf("rent", "nobroker", "rentpay", "redgiraffe"),
        "wallet-loads" to listOf("wallet", "wallet load", "add money"),
        "emi" to listOf("emi"),
        "jewellery" to listOf("jewel", "jewels", "jewellers", "jewellery", "jewelry", "tanishq", "kalyan jewellers", "malabar gold"),
        "government" to listOf("govt", "government", "income tax", "municipal", "gst payment"),
        "insurance" to listOf("insurance", "lic of india"),
        "education" to listOf("school fee", "school fees", "college fee", "university", "tuition"),
        "cash-advance" to listOf("cash withdrawal", "cash advance", "atm"),
        "gift-cards" to listOf("gift card", "giftcard", "gift voucher")
    )

    private val ONLINE_MERCHANTS = listOf(
        "amazon", "flipkart", "myntra", "ajio", "swiggy", "zomato", "blinkit", "zepto",
        "bigbasket", "nykaa", "meesho", "netflix", "spotify", "hotstar", "bookmyshow",
        "makemytrip", "cleartrip", "goibibo", "irctc", "uber", "ola", "redbus", "tata cliq",
        "instamart", "dunzo", "google play", "apple com", "youtube", "prime video", "steam"
    )
}
