package com.example.domain.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.School
import androidx.compose.ui.graphics.vector.ImageVector

data class BottomNavOption(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val isFixed: Boolean = false,
    val adminOnly: Boolean = false
)

/**
 * Configures the persistent Bottom Navigation Bar:
 * - Slots 1 & 2 are always fixed ("home" and "add_prospect") and can never be modified/removed.
 * - Slots 3..5 allow 1 to 3 user-chosen destinations from the Right Menu Drawer,
 *   keeping the total bottom bar button count strictly between 3 and 5.
 */
object BottomNavConfig {

    const val MIN_TOTAL_ITEMS = 3
    const val MAX_TOTAL_ITEMS = 5
    const val MIN_CUSTOM_ITEMS = 1
    const val MAX_CUSTOM_ITEMS = 3

    val FIXED_OPTIONS: List<BottomNavOption> = listOf(
        BottomNavOption(
            route = "home",
            label = "হোম",
            icon = Icons.Filled.Home,
            isFixed = true
        ),
        BottomNavOption(
            route = "add_prospect",
            label = "যুক্ত করুন",
            icon = Icons.Filled.PersonAdd,
            isFixed = true
        )
    )

    val MENU_SELECTABLE_OPTIONS: List<BottomNavOption> = listOf(
        BottomNavOption("profile", "প্রোফাইল", Icons.Filled.Person),
        BottomNavOption("team", "টিম", Icons.Filled.Groups),
        BottomNavOption("dashboard", "ড্যাশবোর্ড", Icons.Filled.Dashboard),
        BottomNavOption("challenge", "চ্যালেঞ্জ", Icons.Filled.EmojiEvents),
        BottomNavOption("messages", "মেসেজ", Icons.Filled.Mail),
        BottomNavOption("calculator", "ক্যালকুলেটর", Icons.Filled.Calculate),
        BottomNavOption("policy_search", "পলিসি অনুসন্ধান", Icons.Filled.Policy),
        BottomNavOption("inventory", "ইনভেন্টরি", Icons.Filled.Inventory2),
        BottomNavOption("school", "স্কুল", Icons.Filled.School),
        BottomNavOption("bima_manual", "বীমা ম্যানুয়াল", Icons.AutoMirrored.Filled.LibraryBooks),
        BottomNavOption("news", "গার্ডিয়ান নিউজ", Icons.Filled.Newspaper),
        BottomNavOption("admin", "অ্যাডভান্স (এডমিন)", Icons.Filled.AdminPanelSettings, adminOnly = true)
    )

    val DEFAULT_CUSTOM_ROUTES: List<String> = listOf("profile")

    fun selectableOptions(isAdmin: Boolean): List<BottomNavOption> =
        MENU_SELECTABLE_OPTIONS.filter { !it.adminOnly || isAdmin }

    fun sanitizeCustomRoutes(
        rawCustomRoutes: List<String>,
        isAdmin: Boolean
    ): List<String> {
        val allowed = selectableOptions(isAdmin).mapTo(HashSet()) { it.route }
        val filtered = rawCustomRoutes
            .map { it.trim() }
            .filter { it in allowed }
            .distinct()
            .take(MAX_CUSTOM_ITEMS)
        return filtered.ifEmpty { DEFAULT_CUSTOM_ROUTES }
    }

    fun resolveOptions(
        rawCustomRoutes: List<String>,
        isAdmin: Boolean
    ): List<BottomNavOption> {
        val mapByRoute = MENU_SELECTABLE_OPTIONS.associateBy { it.route }
        val sanitized = sanitizeCustomRoutes(rawCustomRoutes, isAdmin)
        val customOptions = sanitized.mapNotNull { mapByRoute[it] }
        return FIXED_OPTIONS + customOptions
    }

    fun encodeRoutes(routes: List<String>): String =
        routes.joinToString(",")

    fun decodeRoutes(raw: String?): List<String> =
        raw?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()
}

/**
 * Unactivated accounts (before entering a valid leader code) may only use
 * Calculator and Policy Search (plus Profile so they can enter their leader code).
 * Any other route triggers a leader-code activation prompt.
 */
object InactiveAccessPolicy {
    val ALLOWED_ROUTES: Set<String> = setOf("profile", "calculator", "policy_search")

    fun isRouteAllowed(route: String): Boolean = route in ALLOWED_ROUTES

    fun canNavigate(isAccountActive: Boolean, route: String): Boolean =
        isAccountActive || isRouteAllowed(route)
}
