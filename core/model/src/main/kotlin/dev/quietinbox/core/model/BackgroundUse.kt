package dev.quietinbox.core.model

/**
 * Who built the device's power management. Makers close background apps in their own ways and under
 * their own menu names, so the steps shown to the user depend on it.
 */
enum class DeviceMaker {
    SAMSUNG,
    XIAOMI,
    OPPO,
    VIVO,
    HUAWEI,
    TRANSSION,
    OTHER,
    ;

    companion object {
        /** From `Build.MANUFACTURER` and `Build.BRAND`; sub-brands share the settings app of their maker. */
        fun of(manufacturer: String, brand: String): DeviceMaker {
            val names = setOf(manufacturer.trim().lowercase(), brand.trim().lowercase())
            return when {
                names.any { it == "samsung" } -> SAMSUNG
                names.any { it in setOf("xiaomi", "redmi", "poco", "blackshark") } -> XIAOMI
                names.any { it in setOf("oppo", "realme", "oneplus") } -> OPPO
                names.any { it in setOf("vivo", "iqoo") } -> VIVO
                names.any { it in setOf("huawei", "honor") } -> HUAWEI
                names.any { it in setOf("tecno", "infinix", "itel", "transsion", "tecno mobile limited", "infinix mobility limited") } -> TRANSSION
                else -> OTHER
            }
        }
    }
}

/** What Android itself says about running in the background. A maker's own limits are not visible to an app. */
enum class BackgroundUse {
    /** Exempt from battery optimisation. */
    UNRESTRICTED,

    /** The default for every app: Android may put it to sleep. */
    OPTIMIZED,

    /** Background use was switched off for QuietInbox. */
    RESTRICTED,
}
