package `in`.billsafe.app.core

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class BrandWarrantyGuide(
    val slug: String,
    val brand: String,
    val categories: List<String>,
    val standardWarranty: String,
    val extendedCutoff: String,
    val supportPhone: String,
    val supportEmail: String,
    val grievanceEmail: String,
    val officialPortal: String,
    val commonClaimTraps: List<String>,
    val winningTips: List<String>,
    val lastVerified: String = BrandGuides.DEFAULT_LAST_VERIFIED
)

@Serializable
private data class SharedBrandGuidesPayload(
    val lastVerified: String,
    val sourceNote: String = "",
    val guides: List<BrandWarrantyGuide>
)

/**
 * Loads brand warranty & escalation guides from the shared JSON asset synced from
 * `packages/core/data/brandGuides.json` (single source of truth for web and Android).
 */
object BrandGuides {
    const val DEFAULT_LAST_VERIFIED = "2026-12-01"
    private const val ASSET_PATH = "shared/brandGuides.json"

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var loadedPayload: SharedBrandGuidesPayload? = null

    val LAST_VERIFIED: String
        get() = ensureLoaded().lastVerified

    val ALL: List<BrandWarrantyGuide>
        get() = ensureLoaded().guides

    fun init(context: Context) {
        if (loadedPayload != null) return
        val raw = context.assets.open(ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
        loadedPayload = json.decodeFromString(SharedBrandGuidesPayload.serializer(), raw)
    }

    fun initFromJson(rawJson: String) {
        loadedPayload = json.decodeFromString(SharedBrandGuidesPayload.serializer(), rawJson)
    }

    private fun ensureLoaded(): SharedBrandGuidesPayload {
        loadedPayload?.let { return it }
        // Pure JVM unit-test fallback: read the synced asset file directly from the project tree.
        val candidates = listOf(
            File("src/main/assets/$ASSET_PATH"),
            File("app/src/main/assets/$ASSET_PATH"),
            File("apps/android/app/src/main/assets/$ASSET_PATH")
        )
        val file = candidates.firstOrNull { it.isFile }
        if (file != null) {
            val parsed = json.decodeFromString(
                SharedBrandGuidesPayload.serializer(),
                file.readText(Charsets.UTF_8)
            )
            loadedPayload = parsed
            return parsed
        }
        error("BrandGuides.init(context) must be called before accessing guides on Android.")
    }

    fun bySlug(slug: String): BrandWarrantyGuide? =
        ALL.firstOrNull { it.slug.equals(slug, ignoreCase = true) }

    fun matchBrand(brand: String?): BrandWarrantyGuide? {
        if (brand.isNullOrBlank()) return null
        val q = brand.trim().lowercase()
        return ALL.firstOrNull {
            it.slug.equals(q, ignoreCase = true) ||
                it.brand.lowercase().contains(q) ||
                q.contains(it.slug.lowercase())
        }
    }
}
