package com.pennywiseai.tracker.ui.icons

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Commute
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.LocalGroceryStore
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.SportsMartialArts
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.pennywiseai.shared.data.bootstrap.DefaultCategoryData
import com.pennywiseai.shared.domain.mapping.SharedCategoryMapping
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.database.entity.builtinKey

/**
 * Category visual properties (icons, colors) for Android UI.
 * Keyword-based categorization is delegated to SharedCategoryMapping.
 */
object CategoryMapping {

    data class CategoryInfo(
        @StringRes val label: Int,
        val icon: ImageVector,
        val color: Color,
        val fallbackIcon: ImageVector = Icons.Default.Category
    )

    /**
     * What the user set on a CategoryEntity: its color and its `icon` value in
     * [emoji]: an emoji (#760), possibly one an illustration draws ([CategoryIcons.keyOf]).
     */
    data class UserStyle(
        val colorHex: String,
        val emoji: String?,
        /** Original name of a renamed built-in (#823); null otherwise. */
        val builtinKey: String? = null,
        /** True when [colorHex] is the user's choice rather than a built-in's seed. */
        val customColor: Boolean = true,
        /** A built-in still on its original name — the only kind shown translated. */
        val isBuiltin: Boolean = false
    )

    /**
     * Name → user style, mirrored from the categories table by
     * [com.pennywiseai.tracker.PennyWiseApplication] so the many non-ViewModel
     * icon call sites (BrandIcon, CategoryIcon, IconProvider) can resolve a
     * custom category without plumbing a map through every screen.
     */
    val userStyles = mutableStateMapOf<String, UserStyle>()

    /**
     * Translated name of an un-renamed built-in, or null to show [name] as stored.
     * Storage, rules, budgets and backups all keep the English key; only display
     * changes. A user's own name (a custom category or a renamed built-in, #823)
     * is never translated.
     */
    @StringRes
    fun labelRes(name: String): Int? = labelRes(name, userStyles[name]?.isBuiltin)

    /** [isBuiltin] null = no category row by that name (e.g. the non-seeded "Tax"). */
    @StringRes
    private fun labelRes(name: String, isBuiltin: Boolean?): Int? =
        if (isBuiltin == false) null else builtins[name]?.label

    /** [labelRes] for non-Compose callers (widgets, workers, notifications). */
    fun label(context: Context, name: String): String =
        labelRes(name)?.let(context::getString) ?: name

    /**
     * [label] decided from rows the caller already loaded. A background process
     * (widget refresh, incoming SMS) may run before [userStyles] is mirrored, and
     * an unmirrored custom "Groceries" would otherwise be shown translated.
     */
    fun label(context: Context, name: String, categories: List<CategoryEntity>): String =
        labelRes(name, categories)?.let(context::getString) ?: name

    @StringRes
    fun labelRes(name: String, categories: List<CategoryEntity>): Int? =
        labelRes(name, categories.firstOrNull { it.name == name }?.let { it.builtinKey == it.name })

    /** The user's emoji for [name] when no illustration draws it (those render as the image). */
    fun emojiFor(name: String): String? = CategoryIcons.emojiOf(userStyles[name]?.emoji)

    /** The illustrated icon the user picked for [name], or null when none was picked. */
    fun pickedIconKeyFor(name: String): String? = CategoryIcons.keyOf(userStyles[name]?.emoji)

    /**
     * The illustrated icon to draw for [name]: the user's pick, else the
     * built-in's, else one suggested by the name's words, else a neutral one.
     * Never null: every category has an illustration (an emoji, when set, is
     * drawn instead by the callers that check [emojiFor] first).
     */
    fun iconKeyFor(name: String): String =
        pickedIconKeyFor(name) ?: CategoryIcons.autoKeyFor(name, userStyles[name]?.builtinKey)

    /** [iconKeyFor] as a drawable. */
    @DrawableRes
    fun iconResFor(name: String): Int = CategoryIcons.resourceOf(iconKeyFor(name))
        ?: CategoryIcons.all.getValue(CategoryIcons.neutralKeys.first())

    /**
     * Resolves the display color for a category. Prefers the user's assigned color
     * ([overrideHex], from CategoryEntity), then the built-in palette, then an
     * automatic hue from [CategoryPalette], so user-created categories never
     * render gray in Analytics (#586), and imported ones that all carry the old
     * editor default #4CAF50 (or no colour) still get distinct colours.
     *
     * [dark] picks the dark-theme tone of an automatic hue; composables should
     * use [categoryColor], which reads it from the theme.
     */
    fun colorFor(name: String, overrideHex: String? = null, dark: Boolean = false): Color {
        // A built-in still on its seeded colour is not a user choice: it takes the
        // palette, so the seeded black "Transportation" doesn't vanish on dark cards.
        val style = userStyles[name]
        val builtinKey = style?.builtinKey ?: name
        val isSeed = overrideHex != null && overrideHex.equals(seedColors[builtinKey], ignoreCase = true)
        if (!isSeed && !CategoryPalette.isUnchosen(overrideHex)) {
            CategoryPalette.parseHex(overrideHex!!)?.let { return it }
        }
        if (style != null && style.customColor && !CategoryPalette.isUnchosen(style.colorHex)) {
            CategoryPalette.parseHex(style.colorHex)?.let { return it }
        }
        categories[name]?.color?.let { return it }
        return CategoryPalette.hues[autoHueIndex(name)].forTheme(dark)
    }

    /**
     * The automatic hue for [name]. Among the user's categories still on no
     * colour or the old default, hues are handed out so that siblings differ
     * ([CategoryPalette.assign]); a name outside that set uses its own hash.
     */
    private fun autoHueIndex(name: String): Int {
        val auto = userStyles.entries
            .filter { (_, s) -> !s.isBuiltin && s.builtinKey == null && CategoryPalette.isUnchosen(s.colorHex) }
            .mapTo(HashSet()) { it.key }
        val cached = autoHues
        val hues = if (cached != null && cached.first == auto) {
            cached.second
        } else {
            CategoryPalette.assign(auto).also { autoHues = auto to it }
        }
        return hues[name] ?: CategoryPalette.hueIndex(name)
    }

    @Volatile
    private var autoHues: Pair<Set<String>, Map<String, Int>>? = null

    /**
     * The colour a new category named [name] starts with in the editor (and
     * the AI tool), instead of #4CAF50: its own hue, or the next one no other
     * category already uses.
     */
    fun defaultColorHexFor(name: String): String {
        val taken = userStyles.values.mapTo(HashSet()) { it.colorHex.trim().uppercase() }
        val hues = CategoryPalette.hues
        val start = CategoryPalette.hueIndex(name)
        val free = hues.indices.map { (start + it) % hues.size }
            .firstOrNull { CategoryPalette.toHex(hues[it].light) !in taken }
        return CategoryPalette.toHex(hues[free ?: start].light)
    }

    private val seedColors: Map<String, String> by lazy {
        DefaultCategoryData.ALL.associate { it.name to it.colorHex }
    }

    /**
     * Built-in icon/colour by name. A renamed built-in (#823) is found through its
     * original name, carried in [userStyles], so every `categories[name]` call site
     * keeps working after a rename.
     */
    val categories: Map<String, CategoryInfo> by lazy {
        object : Map<String, CategoryInfo> by builtins {
            // Identity first: a built-in renamed to another's freed name keeps its own icon.
            override fun get(key: String): CategoryInfo? =
                userStyles[key]?.builtinKey?.let { builtins[it] } ?: builtins[key]
            override fun containsKey(key: String): Boolean = get(key) != null
        }
    }

    private val builtins = mapOf(
        "Food & Dining" to CategoryInfo(
            label = R.string.category_food_dining,
            icon = Icons.Default.Restaurant,
            color = Color(0xFFFC8019),
            fallbackIcon = Icons.Default.Fastfood
        ),
        "Groceries" to CategoryInfo(
            label = R.string.category_groceries,
            icon = Icons.Default.ShoppingCart,
            color = Color(0xFF5AC85A),
            fallbackIcon = Icons.Default.LocalGroceryStore
        ),
        "Transportation" to CategoryInfo(
            label = R.string.category_transportation,
            icon = Icons.Default.DirectionsCar,
            // Not the seeded black: the palette colour is drawn on dark cards too.
            color = Color(0xFF5C6BC0),
            fallbackIcon = Icons.Default.Commute
        ),
        "Shopping" to CategoryInfo(
            label = R.string.category_shopping,
            icon = Icons.Default.ShoppingBag,
            color = Color(0xFFFF9900),
            fallbackIcon = Icons.Default.Store
        ),
        "Bills & Utilities" to CategoryInfo(
            label = R.string.category_bills_utilities,
            icon = Icons.Default.Receipt,
            // Not the seeded green it shared with Salary and Income.
            color = Color(0xFF1565C0),
            fallbackIcon = Icons.Default.Payment
        ),
        "Entertainment" to CategoryInfo(
            label = R.string.category_entertainment,
            icon = Icons.Default.MovieFilter,
            color = Color(0xFFE50914),
            fallbackIcon = Icons.Default.PlayCircle
        ),
        "Healthcare" to CategoryInfo(
            label = R.string.category_healthcare,
            icon = Icons.Default.LocalHospital,
            color = Color(0xFF10847E),
            fallbackIcon = Icons.Default.HealthAndSafety
        ),
        "Investments" to CategoryInfo(
            label = R.string.category_investments,
            icon = Icons.AutoMirrored.Filled.TrendingUp,
            color = Color(0xFF00D09C),
            fallbackIcon = Icons.AutoMirrored.Filled.ShowChart
        ),
        "Banking" to CategoryInfo(
            label = R.string.category_banking,
            icon = Icons.Default.AccountBalance,
            color = Color(0xFF004C8F),
            fallbackIcon = Icons.Default.AccountBalanceWallet
        ),
        "Personal Care" to CategoryInfo(
            label = R.string.category_personal_care,
            icon = Icons.Default.Face,
            color = Color(0xFF6A4C93),
            fallbackIcon = Icons.Default.Spa
        ),
        "Education" to CategoryInfo(
            label = R.string.category_education,
            icon = Icons.Default.School,
            color = Color(0xFF673AB7),
            fallbackIcon = Icons.Default.Book
        ),
        "Mobile" to CategoryInfo(
            label = R.string.category_mobile,
            icon = Icons.Default.Smartphone,
            color = Color(0xFF2A3890),
            fallbackIcon = Icons.Default.PhoneAndroid
        ),
        "Fitness" to CategoryInfo(
            label = R.string.category_fitness,
            icon = Icons.Default.FitnessCenter,
            color = Color(0xFFFF3278),
            fallbackIcon = Icons.Default.SportsMartialArts
        ),
        "Insurance" to CategoryInfo(
            label = R.string.category_insurance,
            icon = Icons.Default.Shield,
            color = Color(0xFF0066CC),
            fallbackIcon = Icons.Default.Security
        ),
        "Tax" to CategoryInfo(
            label = R.string.category_tax,
            icon = Icons.Default.AccountBalanceWallet,
            color = Color(0xFF795548),
            fallbackIcon = Icons.Default.Receipt
        ),
        "Bank Charges" to CategoryInfo(
            label = R.string.category_bank_charges,
            icon = Icons.Default.MoneyOff,
            color = Color(0xFF9E9E9E),
            fallbackIcon = Icons.Default.RemoveCircle
        ),
        "Credit Card Payment" to CategoryInfo(
            label = R.string.category_credit_card_payment,
            icon = Icons.Default.CreditCard,
            color = Color(0xFF1976D2),
            fallbackIcon = Icons.Default.Payment
        ),
        "Salary" to CategoryInfo(
            label = R.string.category_salary,
            icon = Icons.Default.Payments,
            color = Color(0xFF4CAF50),
            fallbackIcon = Icons.Default.AttachMoney
        ),
        "Income" to CategoryInfo(
            label = R.string.category_income,
            icon = Icons.Default.AddCircle,
            // Teal, so it doesn't share Salary's green.
            color = Color(0xFF00695C),
            fallbackIcon = Icons.AutoMirrored.Filled.TrendingUp
        ),
        "Rent" to CategoryInfo(
            label = R.string.category_rent,
            icon = Icons.Default.Home,
            color = Color(0xFF7E57C2)
        ),
        "Subscriptions" to CategoryInfo(
            label = R.string.category_subscriptions,
            icon = Icons.Default.Autorenew,
            // Not upstream's #5C6BC0, which Transportation already uses here.
            color = Color(0xFF3949AB)
        ),
        "Gifts" to CategoryInfo(
            label = R.string.category_gifts,
            icon = Icons.Default.CardGiftcard,
            color = Color(0xFFF9A825)
        ),
        "Charity" to CategoryInfo(
            label = R.string.category_charity,
            icon = Icons.Default.VolunteerActivism,
            color = Color(0xFFE57373)
        ),
        "Freelance" to CategoryInfo(
            label = R.string.category_freelance,
            icon = Icons.Default.Work,
            color = Color(0xFF1E88E5)
        ),
        "Travel" to CategoryInfo(
            label = R.string.category_travel,
            icon = Icons.Default.Flight,
            color = Color(0xFF00BCD4),
            fallbackIcon = Icons.Default.AirplanemodeActive
        ),
        "Others" to CategoryInfo(
            label = R.string.category_others,
            icon = Icons.Default.Category,
            color = Color(0xFF757575),
            fallbackIcon = Icons.Default.MoreHoriz
        )
    )

    /**
     * Get category for a merchant name.
     * Delegates to SharedCategoryMapping (single source of truth).
     */
    fun getCategory(merchantName: String): String {
        return SharedCategoryMapping.getCategory(merchantName)
    }
}

/** A category name as the user should read it: built-ins in the app's language. */
@Composable
fun categoryLabel(name: String): String =
    CategoryMapping.labelRes(name)?.let { stringResource(it) } ?: name

/** [CategoryMapping.colorFor] in the current theme's tone. */
@Composable
fun categoryColor(name: String, overrideHex: String? = null): Color =
    CategoryMapping.colorFor(name, overrideHex, dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f)

/**
 * Icon provider with fallback mechanism
 */
object IconProvider {

    /**
     * Get icon for a merchant with fallback logic
     * 1. Try to get brand-specific icon
     * 2. If not found, use category icon
     * 3. If category not found, use default icon
     */
    fun getIconForMerchant(merchantName: String): IconResource {
        BrandIcons.getIconResource(merchantName)?.let { iconRes ->
            return IconResource.DrawableResource(iconRes)
        }

        val category = CategoryMapping.getCategory(merchantName)
        CategoryMapping.emojiFor(category)?.let { return IconResource.Emoji(it, CategoryMapping.colorFor(category)) }
        return illustrated(category)
    }

    /** [category]'s illustrated icon, carrying the colour of its tile. */
    private fun illustrated(category: String): IconResource.DrawableResource =
        IconResource.DrawableResource(
            resId = CategoryMapping.iconResFor(category),
            categoryTint = CategoryMapping.colorFor(category)
        )

    /**
     * Get category info including icon and color
     */
    fun getCategoryInfo(merchantName: String): CategoryMapping.CategoryInfo {
        val category = CategoryMapping.getCategory(merchantName)
        return CategoryMapping.categories[category]
            ?: CategoryMapping.categories["Others"]!!
    }

    /**
     * Get icon for a transaction, using an explicitly set category when available.
     * 1. Try brand-specific icon
     * 2. If not found, use provided category (if valid)
     * 3. Otherwise, derive category from merchant name
     * 4. If still not found, use default icon
     */
    fun getTransactionIcon(merchantName: String, category: String?): IconResource {
        // A user's explicit category emoji or picked icon outranks the
        // auto-detected brand logo (#760).
        if (category.isValidCategoryOverride()) {
            CategoryMapping.emojiFor(category!!)?.let {
                return IconResource.Emoji(it, CategoryMapping.colorFor(category))
            }
            if (CategoryMapping.pickedIconKeyFor(category) != null) return illustrated(category)
        }
        BrandIcons.getIconResource(merchantName)?.let { iconRes ->
            return IconResource.DrawableResource(iconRes)
        }

        val effectiveCategory = if (category.isValidCategoryOverride()) category!!
        else CategoryMapping.getCategory(merchantName)

        CategoryMapping.emojiFor(effectiveCategory)?.let {
            return IconResource.Emoji(it, CategoryMapping.colorFor(effectiveCategory))
        }
        return illustrated(effectiveCategory)
    }

    /**
     * True when [getTransactionIcon] would fall back to the catch-all "Others"
     * illustration for [merchantName]: no brand logo, no emoji, no picked icon.
     * Every such merchant would share one generic glyph, so avatars show the
     * merchant's own initials instead.
     */
    fun isGenericTransactionIcon(merchantName: String, category: String?): Boolean {
        if (BrandIcons.getIconResource(merchantName) != null) return false
        val effectiveCategory = if (category.isValidCategoryOverride()) category!!
        else CategoryMapping.getCategory(merchantName)
        if (CategoryMapping.emojiFor(effectiveCategory) != null) return false
        if (CategoryMapping.pickedIconKeyFor(effectiveCategory) != null) return false
        return CategoryMapping.iconKeyFor(effectiveCategory) == CategoryIcons.builtinKeys["Others"]
    }
}

/**
 * Sealed class for different icon types
 */
sealed class IconResource {
    /**
     * A drawable: a brand logo when [categoryTint] is null, else a category's
     * illustrated icon ([CategoryIcons]) drawn on a soft tile of [categoryTint].
     * `BrandIcon` renders both.
     */
    data class DrawableResource(val resId: Int, val categoryTint: Color? = null) : IconResource() {
        val isBrand: Boolean get() = categoryTint == null
    }
    data class VectorIcon(val icon: ImageVector, val tint: Color) : IconResource()
    /** A user-picked emoji for a custom category (#760); [tint] is the category color. */
    data class Emoji(val emoji: String, val tint: Color) : IconResource()
}

/**
 * Returns true if this category string represents a valid override
 * (non-null, non-blank, not the "Uncategorized" sentinel).
 */
internal fun String?.isValidCategoryOverride(): Boolean =
    !this.isNullOrBlank() && !this.equals("Uncategorized", ignoreCase = true)
