package `in`.billsafe.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector

object BillSafeRoutes {
    const val HOME = "home"
    const val VAULT = "vault"
    const val ADD = "add"
    const val CLAIMS = "claims"
    const val CAMERA_SCAN = "scan/camera"
    const val SETTINGS = "settings"

    const val ASSET_DETAIL = "asset/{assetId}"
    fun assetDetail(assetId: String) = "asset/$assetId"

    const val SHOW_PROOF = "asset/{assetId}/proof"
    fun showProof(assetId: String) = "asset/$assetId/proof"

    const val EDIT_ASSET = "asset/{assetId}/edit"
    fun editAsset(assetId: String) = "asset/$assetId/edit"

    const val TOOL_GSTIN = "tool/gstin"
    const val TOOL_LIFESPAN = "tool/lifespan"
    const val TOOL_COMPLAINT = "tool/complaint"
    const val SOMETHING_BROKE = "something-broke"
    const val SOMETHING_BROKE_WITH_ASSET = "something-broke/{assetId}"
    fun somethingBroke(assetId: String) = "something-broke/$assetId"
    const val GUIDES = "guides"
    const val GUIDE_DETAIL = "guides/{slug}"
    fun guideDetail(slug: String) = "guides/$slug"
    const val PRIVACY = "privacy"
}

data class BottomNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

/** Single rounded Material icon set across the 5-tab bar: Home, Vault, Add, Claims, Settings. */
val BOTTOM_NAV_ITEMS = listOf(
    BottomNavItem(BillSafeRoutes.HOME, "Home", Icons.Rounded.Home),
    BottomNavItem(BillSafeRoutes.VAULT, "Vault", Icons.Rounded.Folder),
    BottomNavItem(BillSafeRoutes.ADD, "Add", Icons.Rounded.Add),
    BottomNavItem(BillSafeRoutes.CLAIMS, "Claims", Icons.AutoMirrored.Rounded.Assignment),
    BottomNavItem(BillSafeRoutes.SETTINGS, "Settings", Icons.Rounded.Settings)
)
