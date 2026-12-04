package com.pennywiseai.tracker.ui.icons

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.database.entity.builtinKey

/**
 * Illustrated category icons: Microsoft Fluent Emoji 3D renders (MIT,
 * © Microsoft Corporation), as selected and converted to WebP by the Cashiro
 * project (AGPL-3.0). Files live in res/drawable-nodpi as `cat_<key>.webp`.
 *
 * Each icon has a stable string [Entry.key] (never a resource id, which
 * changes between builds) and is the 3D render of one Unicode emoji. A
 * picked icon is stored in the existing `CategoryEntity.icon` column as that
 * emoji ([storedValueOf]), the same column the emoji field (#760) writes. So
 * no schema change is needed, backups stay readable by older versions, and a
 * place that draws the column as text (a chip, an old build) still shows a
 * sensible emoji; [keyOf] turns it back into the key.
 */
object CategoryIcons {

    /** One illustrated icon: its stable [key], the Unicode [emoji] it renders, its drawable. */
    class Entry(val key: String, val emoji: String, @DrawableRes val res: Int)

    /** Every shipped icon, in picker order. */
    val entries: List<Entry> = listOf(
        Entry("food_dining", "🍽️", R.drawable.cat_food_dining),
        Entry("food_hamburger", "🍔", R.drawable.cat_food_hamburger),
        Entry("food_pizza", "🍕", R.drawable.cat_food_pizza),
        Entry("food_takeout", "🥡", R.drawable.cat_food_takeout),
        Entry("food_bento_box", "🍱", R.drawable.cat_food_bento_box),
        Entry("food_curry_rice", "🍛", R.drawable.cat_food_curry_rice),
        Entry("food_cooking", "🍳", R.drawable.cat_food_cooking),
        Entry("food_pot_of_food", "🍲", R.drawable.cat_food_pot_of_food),
        Entry("food_ramen", "🍜", R.drawable.cat_food_ramen),
        Entry("food_sandwich", "🥪", R.drawable.cat_food_sandwich),
        Entry("food_stuffed_flatbread", "🥙", R.drawable.cat_food_stuffed_flatbread),
        Entry("food_green_salad", "🥗", R.drawable.cat_food_green_salad),
        Entry("food_poultry_leg", "🍗", R.drawable.cat_food_poultry_leg),
        Entry("beverages_coffee", "☕", R.drawable.cat_beverages_coffee),
        Entry("beverages_tea", "🍵", R.drawable.cat_beverages_tea),
        Entry("beverages_beer", "🍺", R.drawable.cat_beverages_beer),
        Entry("beverages_clinking_glasses", "🥂", R.drawable.cat_beverages_clinking_glasses),
        Entry("beverages_wine_glass", "🍷", R.drawable.cat_beverages_wine_glass),
        Entry("beverages_bubble_tea", "🧋", R.drawable.cat_beverages_bubble_tea),
        Entry("snack_french_fries", "🍟", R.drawable.cat_snack_french_fries),
        Entry("snack_popcorn", "🍿", R.drawable.cat_snack_popcorn),
        Entry("sweet_birthday_cake", "🎂", R.drawable.cat_sweet_birthday_cake),
        Entry("sweet_ice_cream", "🍨", R.drawable.cat_sweet_ice_cream),
        Entry("sweet_doughnut", "🍩", R.drawable.cat_sweet_doughnut),
        Entry("sweet_chocolate_bar", "🍫", R.drawable.cat_sweet_chocolate_bar),
        Entry("fruit_red_apple", "🍎", R.drawable.cat_fruit_red_apple),
        Entry("fruit_banana", "🍌", R.drawable.cat_fruit_banana),
        Entry("fruit_mango", "🥭", R.drawable.cat_fruit_mango),
        Entry("vegetable_carrot", "🥕", R.drawable.cat_vegetable_carrot),
        Entry("vegetable_broccoli", "🥦", R.drawable.cat_vegetable_broccoli),
        Entry("groceries_basket", "🧺", R.drawable.cat_groceries_basket),
        Entry("groceries_bread", "🍞", R.drawable.cat_groceries_bread),
        Entry("groceries_egg", "🥚", R.drawable.cat_groceries_egg),
        Entry("groceries_glass_of_milk", "🥛", R.drawable.cat_groceries_glass_of_milk),
        Entry("groceries_cut_of_meat", "🥩", R.drawable.cat_groceries_cut_of_meat),
        Entry("groceries_fish", "🐟", R.drawable.cat_groceries_fish),
        Entry("groceries_baby_bottle", "🍼", R.drawable.cat_groceries_baby_bottle),
        Entry("groceries_lotion_bottle", "🧴", R.drawable.cat_groceries_lotion_bottle),
        Entry("groceries_soap", "🧼", R.drawable.cat_groceries_soap),
        Entry("groceries_toothbrush", "🪥", R.drawable.cat_groceries_toothbrush),
        Entry("health_hospital", "🏥", R.drawable.cat_health_hospital),
        Entry("health_stethoscope", "🩺", R.drawable.cat_health_stethoscope),
        Entry("health_pill", "💊", R.drawable.cat_health_pill),
        Entry("health_syringe", "💉", R.drawable.cat_health_syringe),
        Entry("health_ambulance", "🚑", R.drawable.cat_health_ambulance),
        Entry("health_tooth", "🦷", R.drawable.cat_health_tooth),
        Entry("health_adhesive_bandage", "🩹", R.drawable.cat_health_adhesive_bandage),
        Entry("health_mending_heart", "❤️‍🩹", R.drawable.cat_health_mending_heart),
        Entry("health_health_worker_light", "🧑‍⚕️", R.drawable.cat_health_health_worker_light),
        Entry("health_cigarette", "🚬", R.drawable.cat_health_cigarette),
        Entry("human_baby", "👶", R.drawable.cat_human_baby),
        Entry("human_parents", "👪", R.drawable.cat_human_parents),
        Entry("human_grandparents", "🧓", R.drawable.cat_human_grandparents),
        Entry("animal_dog_face", "🐶", R.drawable.cat_animal_dog_face),
        Entry("animal_cat_face", "🐱", R.drawable.cat_animal_cat_face),
        Entry("animal_bird", "🐦", R.drawable.cat_animal_bird),
        Entry("animal_rabbit_face", "🐰", R.drawable.cat_animal_rabbit_face),
        Entry("animal_parrot", "🦜", R.drawable.cat_animal_parrot),
        Entry("shopping_shopping_bags", "🛍️", R.drawable.cat_shopping_shopping_bags),
        Entry("shopping_shopping_cart", "🛒", R.drawable.cat_shopping_shopping_cart),
        Entry("shopping_t_shirt", "👕", R.drawable.cat_shopping_t_shirt),
        Entry("shopping_dress", "👗", R.drawable.cat_shopping_dress),
        Entry("shopping_jeans", "👖", R.drawable.cat_shopping_jeans),
        Entry("shopping_sari", "🥻", R.drawable.cat_shopping_sari),
        Entry("shopping_mans_shoe", "👞", R.drawable.cat_shopping_mans_shoe),
        Entry("shopping_high_heeled_shoe", "👠", R.drawable.cat_shopping_high_heeled_shoe),
        Entry("shopping_handbag", "👜", R.drawable.cat_shopping_handbag),
        Entry("shopping_backpack", "🎒", R.drawable.cat_shopping_backpack),
        Entry("shopping_briefcase", "💼", R.drawable.cat_shopping_briefcase),
        Entry("shopping_sunglasses", "🕶️", R.drawable.cat_shopping_sunglasses),
        Entry("shopping_gem_stone", "💎", R.drawable.cat_shopping_gem_stone),
        Entry("shopping_lipstick", "💄", R.drawable.cat_shopping_lipstick),
        Entry("stationary_wrapped_gift", "🎁", R.drawable.cat_stationary_wrapped_gift),
        Entry("stationary_books", "📚", R.drawable.cat_stationary_books),
        Entry("stationary_open_book", "📖", R.drawable.cat_stationary_open_book),
        Entry("stationary_notebook", "📓", R.drawable.cat_stationary_notebook),
        Entry("stationary_memo", "📝", R.drawable.cat_stationary_memo),
        Entry("stationary_clipboard", "📋", R.drawable.cat_stationary_clipboard),
        Entry("stationary_card_file_box", "🗃️", R.drawable.cat_stationary_card_file_box),
        Entry("stationary_label", "🏷️", R.drawable.cat_stationary_label),
        Entry("stationary_ledger", "📒", R.drawable.cat_stationary_ledger),
        Entry("stationary_page_facing_up", "📄", R.drawable.cat_stationary_page_facing_up),
        Entry("stationary_artist_palette", "🎨", R.drawable.cat_stationary_artist_palette),
        Entry("stationary_newspaper", "📰", R.drawable.cat_stationary_newspaper),
        Entry("finance_bank", "🏦", R.drawable.cat_finance_bank),
        Entry("finance_bar_chart", "📊", R.drawable.cat_finance_bar_chart),
        Entry("finance_chart_increasing", "📈", R.drawable.cat_finance_chart_increasing),
        Entry("finance_chart_decreasing", "📉", R.drawable.cat_finance_chart_decreasing),
        Entry("finance_classical_building", "🏛️", R.drawable.cat_finance_classical_building),
        Entry("finance_coin", "🪙", R.drawable.cat_finance_coin),
        Entry("finance_credit_card", "💳", R.drawable.cat_finance_credit_card),
        Entry("finance_currency_exchange", "💱", R.drawable.cat_finance_currency_exchange),
        Entry("finance_dollar_banknote", "💵", R.drawable.cat_finance_dollar_banknote),
        Entry("finance_euro_banknote", "💶", R.drawable.cat_finance_euro_banknote),
        Entry("finance_heavy_dollar_sign", "💲", R.drawable.cat_finance_heavy_dollar_sign),
        Entry("finance_money_bag", "💰", R.drawable.cat_finance_money_bag),
        Entry("finance_money_with_wings", "💸", R.drawable.cat_finance_money_with_wings),
        Entry("tool_electronic_mobile_phone", "📱", R.drawable.cat_tool_electronic_mobile_phone),
        Entry("tool_electronic_laptop", "💻", R.drawable.cat_tool_electronic_laptop),
        Entry("tool_electronic_television", "📺", R.drawable.cat_tool_electronic_television),
        Entry("tool_electronic_high_voltage", "⚡", R.drawable.cat_tool_electronic_high_voltage),
        Entry("tool_electronic_light_bulb", "💡", R.drawable.cat_tool_electronic_light_bulb),
        Entry("tool_electronic_clapper_board", "🎬", R.drawable.cat_tool_electronic_clapper_board),
        Entry("tool_electronic_headphone", "🎧", R.drawable.cat_tool_electronic_headphone),
        Entry("tool_electronic_video_game", "🎮", R.drawable.cat_tool_electronic_video_game),
        Entry("tool_electronic_camera", "📷", R.drawable.cat_tool_electronic_camera),
        Entry("tool_electronic_hammer_and_wrench", "🛠️", R.drawable.cat_tool_electronic_hammer_and_wrench),
        Entry("tool_electronic_toolbox", "🧰", R.drawable.cat_tool_electronic_toolbox),
        Entry("tool_electronic_key", "🔑", R.drawable.cat_tool_electronic_key),
        Entry("tool_electronic_locked_with_key", "🔐", R.drawable.cat_tool_electronic_locked_with_key),
        Entry("tool_electronic_gear", "⚙️", R.drawable.cat_tool_electronic_gear),
        Entry("tool_electronic_telephone", "☎️", R.drawable.cat_tool_electronic_telephone),
        Entry("tool_electronic_watch", "⌚", R.drawable.cat_tool_electronic_watch),
        Entry("travel_transport_airplane", "✈️", R.drawable.cat_travel_transport_airplane),
        Entry("travel_transport_automobile", "🚗", R.drawable.cat_travel_transport_automobile),
        Entry("travel_transport_taxi", "🚕", R.drawable.cat_travel_transport_taxi),
        Entry("travel_transport_auto_rickshaw", "🛺", R.drawable.cat_travel_transport_auto_rickshaw),
        Entry("travel_transport_bus", "🚌", R.drawable.cat_travel_transport_bus),
        Entry("travel_transport_metro", "🚇", R.drawable.cat_travel_transport_metro),
        Entry("travel_transport_motor_scooter", "🛵", R.drawable.cat_travel_transport_motor_scooter),
        Entry("travel_transport_motorcycle", "🏍️", R.drawable.cat_travel_transport_motorcycle),
        Entry("travel_transport_fuel_pump", "⛽", R.drawable.cat_travel_transport_fuel_pump),
        Entry("travel_transport_delivery_truck", "🚚", R.drawable.cat_travel_transport_delivery_truck),
        Entry("travel_transport_package", "📦", R.drawable.cat_travel_transport_package),
        Entry("travel_transport_luggage", "🧳", R.drawable.cat_travel_transport_luggage),
        Entry("travel_transport_ticket", "🎫", R.drawable.cat_travel_transport_ticket),
        Entry("travel_transport_passenger_ship", "🛳️", R.drawable.cat_travel_transport_passenger_ship),
        Entry("travel_transport_globe_showing_asia_australia", "🌏", R.drawable.cat_travel_transport_globe_showing_asia_australia),
        Entry("event_and_place_house", "🏠", R.drawable.cat_event_and_place_house),
        Entry("event_and_place_house_with_garden", "🏡", R.drawable.cat_event_and_place_house_with_garden),
        Entry("event_and_place_hotel", "🏨", R.drawable.cat_event_and_place_hotel),
        Entry("event_and_place_convenience_store", "🏪", R.drawable.cat_event_and_place_convenience_store),
        Entry("event_and_place_department_store", "🏬", R.drawable.cat_event_and_place_department_store),
        Entry("event_and_place_couch_and_lamp", "🛋️", R.drawable.cat_event_and_place_couch_and_lamp),
        Entry("event_and_place_graduation_cap", "🎓", R.drawable.cat_event_and_place_graduation_cap),
        Entry("event_and_place_wedding", "💒", R.drawable.cat_event_and_place_wedding),
        Entry("event_and_place_diya_lamp", "🪔", R.drawable.cat_event_and_place_diya_lamp),
        Entry("event_and_place_party_popper", "🎉", R.drawable.cat_event_and_place_party_popper),
        Entry("event_and_place_christmas_tree", "🎄", R.drawable.cat_event_and_place_christmas_tree),
        Entry("event_and_place_hindu_temple", "🛕", R.drawable.cat_event_and_place_hindu_temple),
        Entry("event_and_place_desert_island", "🏝️", R.drawable.cat_event_and_place_desert_island),
        Entry("sports_soccer_ball", "⚽", R.drawable.cat_sports_soccer_ball),
        Entry("sports_cricket_game", "🏏", R.drawable.cat_sports_cricket_game),
        Entry("sports_badminton", "🏸", R.drawable.cat_sports_badminton),
        Entry("sports_tennis", "🎾", R.drawable.cat_sports_tennis),
        Entry("sports_man_lifting_weights", "🏋️‍♂️", R.drawable.cat_sports_man_lifting_weights),
        Entry("sports_flexed_biceps_light", "💪", R.drawable.cat_sports_flexed_biceps_light),
        Entry("sports_trophy", "🏆", R.drawable.cat_sports_trophy),
        Entry("flower_and_tree_potted_plant", "🪴", R.drawable.cat_flower_and_tree_potted_plant),
        Entry("flower_and_tree_bouquet", "💐", R.drawable.cat_flower_and_tree_bouquet),
        Entry("flower_and_tree_four_leaf_clover", "🍀", R.drawable.cat_flower_and_tree_four_leaf_clover),
        Entry("musical_instrument_guitar", "🎸", R.drawable.cat_musical_instrument_guitar),
    )

    /** key → drawable, in picker order. */
    val all: Map<String, Int> = entries.associateTo(LinkedHashMap()) { it.key to it.res }

    private val byKey: Map<String, Entry> = entries.associateBy { it.key }
    private val byEmoji: Map<String, Entry> = entries.associateBy { normaliseEmoji(it.emoji) }

    /** Picker sections: a label and the key prefixes it gathers. */
    enum class Section(@StringRes val label: Int, vararg val prefixes: String) {
        FOOD(R.string.category_icons_section_food, "food_", "beverages_", "snack_", "sweet_"),
        GROCERIES(R.string.category_icons_section_groceries, "groceries_", "fruit_", "vegetable_"),
        HOME(R.string.category_icons_section_home, "event_and_place_"),
        TRAVEL(R.string.category_icons_section_travel, "travel_transport_"),
        MONEY(R.string.category_icons_section_money, "finance_"),
        SHOPPING(R.string.category_icons_section_shopping, "shopping_"),
        TECH(R.string.category_icons_section_tech, "tool_electronic_"),
        HEALTH(R.string.category_icons_section_health, "health_", "sports_"),
        PEOPLE(R.string.category_icons_section_people, "human_", "animal_"),
        OTHER(R.string.category_icons_section_other, "stationary_", "flower_and_tree_", "musical_instrument_"),
        ;

        val keys: List<String> by lazy { all.keys.filter { k -> prefixes.any(k::startsWith) } }
    }

    @DrawableRes
    fun resourceOf(key: String?): Int? = key?.let(all::get)

    /** What a picked icon is stored as in `CategoryEntity.icon`: its emoji. */
    fun storedValueOf(key: String): String? = byKey[key]?.emoji

    /**
     * The icon key a category's `icon` value stands for: the emoji the user
     * picked, typed or imported, when one of the illustrations draws it
     * (skin tones and variation selectors ignored); null otherwise.
     */
    fun keyOf(iconValue: String?): String? =
        iconValue?.takeIf { it.isNotBlank() }?.let { byEmoji[normaliseEmoji(it.trim())]?.key }

    /** A category's `icon` value when it is an emoji with no illustration, drawn as text. */
    fun emojiOf(iconValue: String?): String? =
        iconValue?.takeIf { it.isNotBlank() && keyOf(it) == null }

    /** The emoji [key] draws, for labels and search. */
    fun emojiFor(key: String): String? = byKey[key]?.emoji

    internal fun normaliseEmoji(emoji: String): String = buildString {
        var i = 0
        while (i < emoji.length) {
            val cp = emoji.codePointAt(i)
            if (cp != 0xFE0F && cp !in 0x1F3FB..0x1F3FF) appendCodePoint(cp)
            i += Character.charCount(cp)
        }
    }

    /** Built-in category → illustrated icon (the original English name is the key). */
    val builtinKeys: Map<String, String> = mapOf(
        "Food & Dining" to "food_dining",
        "Groceries" to "groceries_basket",
        "Transportation" to "travel_transport_automobile",
        "Shopping" to "shopping_shopping_bags",
        "Bills & Utilities" to "tool_electronic_high_voltage",
        "Entertainment" to "tool_electronic_clapper_board",
        "Healthcare" to "health_stethoscope",
        "Investments" to "finance_chart_increasing",
        "Banking" to "finance_bank",
        "Personal Care" to "groceries_lotion_bottle",
        "Education" to "event_and_place_graduation_cap",
        "Mobile" to "tool_electronic_mobile_phone",
        "Fitness" to "sports_man_lifting_weights",
        "Insurance" to "stationary_clipboard",
        "Tax" to "stationary_memo",
        "Bank Charges" to "finance_classical_building",
        "Credit Card Payment" to "finance_credit_card",
        "Salary" to "finance_money_bag",
        "Income" to "finance_dollar_banknote",
        "Travel" to "travel_transport_airplane",
        "Subscriptions" to "tool_electronic_television",
        "Rent" to "event_and_place_house",
        "Gifts" to "stationary_wrapped_gift",
        "Charity" to "health_mending_heart",
        "Freelance" to "tool_electronic_laptop",
        "Others" to "stationary_card_file_box",
    )

    /** Neutral icons for a name no keyword matches, chosen by a hash of the name. */
    internal val neutralKeys = listOf(
        "stationary_card_file_box",
        "stationary_label",
        "stationary_ledger",
        "stationary_page_facing_up",
    )

    fun neutralKeyFor(name: String): String =
        neutralKeys[Math.floorMod(CategoryPalette.stableHash(CategoryPalette.normalise(name)), neutralKeys.size)]

    /**
     * Name keywords → icon, first match wins, so the specific entries ("credit
     * card", "insurance", "food delivery") come before the broad ones ("bill",
     * "shopping", "home"). Keywords are lower-case words; a multi-word keyword
     * matches as a phrase. A keyword of four letters or more also matches words
     * it begins ("grocer" → "groceries"); a shorter one, or one ending in "!",
     * only matches whole (plural allowed), so "emi" doesn't fire on "premium"
     * nor "work!" on "workout".
     */
    internal val keywordTable: List<Pair<String, List<String>>> = listOf(
        "finance_credit_card" to listOf("credit card", "card bill", "card payment", "cc bill", "creditcard"),
        "finance_money_with_wings" to listOf("emi", "loan", "repayment", "mortgage", "debt", "borrow", "lend", "lent", "udhar", "kisht", "installment", "instalment"),
        "stationary_clipboard" to listOf("insurance", "policy", "premium", "lic", "mediclaim"),
        "stationary_memo" to listOf("tax", "gst", "tds", "itr"),
        "finance_currency_exchange" to listOf("transfer", "forex", "exchange", "remittance", "remit"),
        "finance_money_bag" to listOf("salary", "payroll", "wage", "paycheck", "stipend", "bonus", "pension"),
        "finance_chart_decreasing" to listOf("loss"),
        "finance_chart_increasing" to listOf("invest", "stock", "share", "sip", "mutual fund", "mf", "equity", "trading", "demat", "dividend", "portfolio", "fd", "fixed deposit", "ppf", "nps"),
        "finance_coin" to listOf("crypto", "bitcoin", "saving", "piggy", "coin", "change"),
        // Before "cash", so Cashback doesn't share Cash's banknote: a reward, not money drawn.
        "stationary_wrapped_gift" to listOf("cashback", "cash back", "reward", "rewards"),
        "finance_dollar_banknote" to listOf("income", "cash", "atm", "withdrawal", "refund", "reimbursement", "earning", "allowance", "pocket money"),
        "shopping_briefcase" to listOf("freelance", "business", "office", "work!", "client", "consulting", "professional"),
        "finance_bank" to listOf("bank", "banking", "interest"),

        "food_takeout" to listOf("food delivery", "swiggy", "zomato", "takeaway", "takeout", "order in"),
        "beverages_coffee" to listOf("coffee", "cafe", "starbucks"),
        "beverages_tea" to listOf("tea", "chai"),
        "beverages_wine_glass" to listOf("wine", "alcohol", "liquor", "daru"),
        "beverages_beer" to listOf("beer", "bar", "pub", "brewery"),
        "beverages_bubble_tea" to listOf("juice", "shake", "boba", "smoothie"),
        "beverages_clinking_glasses" to listOf("drink", "cheers"),
        "food_bento_box" to listOf("lunch", "tiffin", "canteen", "mess!", "dabba"),
        "food_sandwich" to listOf("breakfast", "sandwich"),
        "food_hamburger" to listOf("fast food", "burger", "mcdonald"),
        "food_pizza" to listOf("pizza"),
        "food_ramen" to listOf("noodle", "ramen", "chinese"),
        "food_stuffed_flatbread" to listOf("shawarma", "roll", "wrap", "kebab", "street food"),
        "food_green_salad" to listOf("salad", "diet", "healthy food"),
        "food_poultry_leg" to listOf("chicken"),
        "food_cooking" to listOf("cooking", "kitchen", "lpg", "gas cylinder", "cylinder"),
        "food_pot_of_food" to listOf("catering", "cook!"),
        "snack_french_fries" to listOf("snack", "chips"),
        "snack_popcorn" to listOf("popcorn"),
        "sweet_birthday_cake" to listOf("birthday", "cake"),
        "sweet_chocolate_bar" to listOf("chocolate"),
        "sweet_ice_cream" to listOf("dessert", "sweet", "ice cream", "mithai"),
        "sweet_doughnut" to listOf("doughnut", "donut", "pastry"),
        "food_dining" to listOf("dining", "restaurant", "eat", "eating out", "dine", "dinner", "hotel food", "dhaba"),

        "groceries_basket" to listOf("grocer", "kirana", "supermarket", "mart", "bigbasket", "blinkit", "zepto", "dmart", "provision", "ration", "instamart"),
        "groceries_glass_of_milk" to listOf("milk", "dairy", "doodh"),
        "vegetable_broccoli" to listOf("vegetable", "veggie", "sabzi", "sabji"),
        "vegetable_carrot" to listOf("produce"),
        "fruit_red_apple" to listOf("fruit"),
        "groceries_bread" to listOf("bakery", "bread"),
        "groceries_cut_of_meat" to listOf("meat", "mutton", "butcher"),
        "groceries_fish" to listOf("fish", "seafood"),
        "groceries_egg" to listOf("egg"),

        "travel_transport_fuel_pump" to listOf("fuel", "petrol", "diesel", "gas", "cng", "ev charging", "charging"),
        "travel_transport_taxi" to listOf("cab", "taxi", "uber", "ola", "rapido", "ride"),
        "travel_transport_auto_rickshaw" to listOf("auto!", "rickshaw", "tuk"),
        "travel_transport_metro" to listOf("metro", "subway", "train", "rail", "irctc", "local train"),
        "travel_transport_bus" to listOf("bus", "redbus"),
        "travel_transport_airplane" to listOf("flight", "air", "airline", "airfare", "airport"),
        "travel_transport_motor_scooter" to listOf("scooter", "two wheeler", "activa"),
        "travel_transport_motorcycle" to listOf("bike", "motorcycle", "motorbike"),
        "travel_transport_passenger_ship" to listOf("cruise", "ferry", "boat"),
        "travel_transport_globe_showing_asia_australia" to listOf("international", "abroad", "visa", "passport"),
        "event_and_place_hotel" to listOf("hotel", "stay!", "airbnb", "hostel", "lodging", "accommodation", "oyo"),
        "travel_transport_ticket" to listOf("ticket"),
        "travel_transport_luggage" to listOf("travel", "trip", "holiday", "vacation", "tour", "luggage"),
        "event_and_place_desert_island" to listOf("beach", "island", "resort"),
        "travel_transport_package" to listOf("courier", "shipping", "parcel", "postage", "delivery"),
        "travel_transport_delivery_truck" to listOf("moving", "relocation", "logistics", "truck", "packers"),
        "travel_transport_automobile" to listOf("car", "vehicle", "parking", "toll", "fastag", "transport", "commute", "driver"),

        "tool_electronic_high_voltage" to listOf("electricity", "electric", "power", "utility", "utilities", "bijli", "water", "bill"),
        "tool_electronic_laptop" to listOf("internet", "wifi", "wi fi", "broadband", "fiber", "fibre", "isp", "software", "computer", "laptop", "cloud", "electronic", "gadget", "app"),
        "tool_electronic_mobile_phone" to listOf("mobile", "phone", "recharge", "prepaid", "postpaid", "sim", "telecom", "jio", "airtel"),
        "tool_electronic_telephone" to listOf("landline", "telephone"),
        "tool_electronic_television" to listOf("tv", "dth", "cable", "ott", "streaming", "netflix", "prime", "hotstar", "subscription", "membership"),
        "stationary_newspaper" to listOf("newspaper", "news", "magazine"),
        "tool_electronic_headphone" to listOf("music", "spotify", "audio", "podcast"),
        "musical_instrument_guitar" to listOf("hobby", "hobbies", "instrument", "guitar"),
        "tool_electronic_clapper_board" to listOf("movie", "cinema", "film", "entertainment", "theatre", "theater", "pvr", "bookmyshow", "show!"),
        "tool_electronic_video_game" to listOf("game", "gaming", "playstation", "xbox", "steam"),
        "event_and_place_party_popper" to listOf("party", "celebration", "event", "outing", "fun"),

        "health_tooth" to listOf("dental", "dentist", "teeth", "tooth"),
        "health_pill" to listOf("medicine", "pharmacy", "chemist", "medical", "meds", "drug", "tablet"),
        "health_hospital" to listOf("hospital", "clinic", "surgery"),
        "health_syringe" to listOf("vaccine", "vaccination", "injection", "lab", "diagnostic"),
        "health_ambulance" to listOf("emergency", "ambulance"),
        "health_cigarette" to listOf("smoke", "smoking", "cigarette", "tobacco"),
        "health_stethoscope" to listOf("doctor", "health", "healthcare", "consultation", "checkup", "physio", "therapy"),
        "sports_man_lifting_weights" to listOf("gym", "fitness", "workout", "exercise"),
        "sports_flexed_biceps_light" to listOf("yoga", "training", "coach"),
        "sports_cricket_game" to listOf("cricket", "sport"),
        "sports_badminton" to listOf("badminton"),
        "sports_tennis" to listOf("tennis"),
        "sports_soccer_ball" to listOf("football", "soccer"),
        "sports_trophy" to listOf("reward", "prize", "award", "winning", "lottery", "contest"),

        "shopping_lipstick" to listOf("beauty", "makeup", "cosmetic", "salon", "parlour", "parlor", "spa", "grooming", "haircut", "barber", "nail"),
        "groceries_lotion_bottle" to listOf("personal care", "skincare", "skin care", "self care", "toiletries", "care!"),
        "groceries_toothbrush" to listOf("hygiene"),
        "groceries_soap" to listOf("cleaning", "laundry", "detergent", "maid", "housekeeping", "dry clean"),
        "shopping_sari" to listOf("saree", "sari", "ethnic"),
        "shopping_dress" to listOf("dress"),
        "shopping_jeans" to listOf("jeans"),
        "shopping_t_shirt" to listOf("clothes", "clothing", "apparel", "fashion", "garment", "outfit"),
        "shopping_mans_shoe" to listOf("shoe", "footwear", "sneaker"),
        "shopping_high_heeled_shoe" to listOf("heels", "sandal"),
        "shopping_handbag" to listOf("bag", "accessories", "accessory"),
        "shopping_backpack" to listOf("backpack", "school supplies"),
        "shopping_gem_stone" to listOf("jewellery", "jewelry", "gold", "silver", "diamond"),
        "shopping_sunglasses" to listOf("eyewear", "optical", "glasses", "spectacles", "lens", "sunglasses"),
        "tool_electronic_watch" to listOf("watch"),
        "tool_electronic_camera" to listOf("camera", "photo", "photography"),
        "tool_electronic_toolbox" to listOf("tools", "hardware", "diy"),
        "event_and_place_department_store" to listOf("mall", "department store"),
        "event_and_place_convenience_store" to listOf("convenience", "general store", "store", "pan shop"),
        "shopping_shopping_cart" to listOf("amazon", "flipkart", "online shopping", "ecommerce", "e commerce", "myntra", "meesho", "nykaa"),
        "shopping_shopping_bags" to listOf("shopping", "shop", "purchase"),

        "event_and_place_graduation_cap" to listOf("education", "school", "college", "university", "tuition", "course", "coaching", "exam", "class", "learning", "study"),
        "stationary_books" to listOf("book", "library", "kindle"),
        "stationary_notebook" to listOf("stationery", "stationary", "supplies"),
        "stationary_artist_palette" to listOf("art", "craft", "painting"),
        "human_baby" to listOf("baby", "kid", "child", "children", "diaper", "toy", "childcare", "daycare", "creche"),
        "groceries_baby_bottle" to listOf("formula", "infant"),
        "human_grandparents" to listOf("grandparent", "elderly", "old age"),
        "human_parents" to listOf("family", "parent", "spouse", "wife", "husband", "household help"),
        "animal_dog_face" to listOf("pet", "dog", "puppy", "vet", "veterinary"),
        "animal_cat_face" to listOf("cat", "kitten"),
        "animal_bird" to listOf("bird"),
        "stationary_wrapped_gift" to listOf("gift", "present", "gifting", "shagun"),
        "health_mending_heart" to listOf("charity", "donation", "donate", "ngo", "zakat", "tithe"),
        "event_and_place_hindu_temple" to listOf("temple", "pooja", "puja", "religious", "prayer", "mandir", "devotion", "worship"),
        "event_and_place_wedding" to listOf("wedding", "marriage", "shaadi"),
        "event_and_place_diya_lamp" to listOf("diwali", "festival", "festive", "deepavali"),
        "event_and_place_christmas_tree" to listOf("christmas", "xmas"),
        "flower_and_tree_bouquet" to listOf("flower", "florist"),
        "flower_and_tree_potted_plant" to listOf("garden", "gardening", "plant", "nursery"),

        "finance_classical_building" to listOf("bank charge", "charge", "fee", "penalty", "fine!", "government", "govt", "municipal", "legal", "court"),
        "tool_electronic_hammer_and_wrench" to listOf("repair", "maintenance", "service", "plumber", "electrician", "carpenter", "servicing"),
        "event_and_place_couch_and_lamp" to listOf("furniture", "decor", "furnishing", "household", "appliance"),
        "event_and_place_house_with_garden" to listOf("property", "real estate", "land", "plot"),
        "tool_electronic_key" to listOf("deposit", "security deposit", "advance"),
        "tool_electronic_locked_with_key" to listOf("locker", "security"),
        "event_and_place_house" to listOf("rent", "house", "home!", "housing", "pg", "flat!", "apartment", "society"),
        "stationary_ledger" to listOf("account", "accounting", "ledger", "budget", "expense"),
        "stationary_label" to listOf("misc", "miscellaneous", "other", "general", "uncategorized", "uncategorised"),
    )

    /** Keyword table pre-split into word lists. */
    private val keywordWords: List<Pair<String, List<List<String>>>> by lazy {
        keywordTable.map { (key, kws) -> key to kws.map { it.split(' ') } }
    }

    /**
     * The illustrated icon a category name suggests from its words, or null
     * when no keyword matches (callers then fall back to [neutralKeyFor]).
     */
    fun keywordKeyFor(name: String): String? {
        val words = words(name)
        if (words.isEmpty()) return null
        return keywordWords.firstOrNull { (_, kws) -> kws.any { kw -> matchesPhrase(words, kw) } }?.first
    }

    /** The illustrated icon to draw for [category]: its picked key, else [autoKeyFor]. */
    fun keyFor(category: CategoryEntity): String =
        keyOf(category.icon) ?: autoKeyFor(category.name, category.builtinKey)

    /** The icon for [name] with no user choice: built-in first, then keywords, then a neutral one. */
    fun autoKeyFor(name: String, builtinKey: String? = null): String =
        (builtinKey ?: name).let(builtinKeys::get)
            ?: keywordKeyFor(name)
            ?: neutralKeyFor(name)

    /**
     * Keys whose file name or keywords contain every word of [query], for the
     * picker's search ("car" finds the automobile and the fuel pump by keyword).
     */
    fun search(query: String): List<String> {
        val q = words(query)
        if (q.isEmpty()) return all.keys.toList()
        val tags = searchTags
        return all.keys.filter { key -> q.all { w -> tags.getValue(key).any { it.startsWith(w) } } }
    }

    private val searchTags: Map<String, Set<String>> by lazy {
        val byKey = HashMap<String, MutableSet<String>>()
        for (key in all.keys) {
            byKey[key] = key.split('_').filter { it.length > 1 && it != "and" }.toMutableSet()
        }
        for ((key, kws) in keywordTable) byKey[key]?.addAll(kws.flatMap { it.removeSuffix("!").split(' ') })
        builtinKeys.forEach { (name, key) -> byKey[key]?.addAll(words(name)) }
        byKey
    }

    /** Lower-case words of [text]: accents dropped, anything else not a letter or digit splits. */
    internal fun words(text: String): List<String> {
        val plain = java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return plain.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    }

    private fun matchesPhrase(words: List<String>, phrase: List<String>): Boolean {
        if (phrase.size == 1) return words.any { matchesWord(it, phrase[0]) }
        for (start in 0..words.size - phrase.size) {
            if (phrase.indices.all { i -> matchesWord(words[start + i], phrase[i]) }) return true
        }
        return false
    }

    private fun matchesWord(word: String, keyword: String): Boolean {
        val exact = keyword.endsWith('!')
        val kw = keyword.removeSuffix("!")
        return word == kw ||
            word == kw + "s" ||
            word == kw + "es" ||
            (!exact && kw.length >= 4 && word.startsWith(kw))
    }
}
