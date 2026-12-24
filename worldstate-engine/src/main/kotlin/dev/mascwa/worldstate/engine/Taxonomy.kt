package dev.mascwa.worldstate.engine

/**
 * The story taxonomy of Chapter 10, with the exact display labels of §17.2. Stored values are the enum
 * names; labels are what a reader sees.
 */
enum class PlotRole(val label: String) {
    FORESHADOWING("FORESHADOWING"),
    INCITING_INCIDENT("INCITING INCIDENT"),
    ESCALATION("ESCALATION"),

    /** Always starts provisional (§10.1), so its label carries POSSIBLE until confirmed (§17.2, Phase 7). */
    TURNING_POINT("POSSIBLE TURNING POINT"),
    FALLOUT("FALLOUT"),
    REVERSAL("REVERSAL"),
    WORLD_DETAIL("WORLD DETAIL");

    /** FALLOUT and REVERSAL must name the earlier story they follow from or undo (§10.1, §14.4). */
    val needsEarlierStory: Boolean get() = this == FALLOUT || this == REVERSAL
}

/** §17.2's labels for the ten systems of §10.2. */
val WorldSystem.label: String
    get() = when (this) {
        WorldSystem.TECH_AI -> "TECH & AI"
        WorldSystem.LABOR_ECONOMY -> "LABOR & ECONOMY"
        WorldSystem.POWER_GOVERNANCE -> "POWER & GOVERNANCE"
        WorldSystem.RIGHTS_SOCIETY -> "RIGHTS & SOCIETY"
        WorldSystem.CLIMATE_ENVIRONMENT -> "CLIMATE & ENVIRONMENT"
        WorldSystem.HEALTH_BIOLOGY -> "HEALTH & BIOLOGY"
        WorldSystem.INFRASTRUCTURE_CITIES -> "INFRASTRUCTURE & CITIES"
        WorldSystem.INFORMATION_MEDIA -> "INFORMATION & MEDIA"
        WorldSystem.CONFLICT_SECURITY -> "CONFLICT & SECURITY"
        WorldSystem.SCIENCE_FRONTIERS -> "SCIENCE & FRONTIERS"
    }

/** §10.3: magnitude classes, from the three dimensions. */
enum class Magnitude {
    RIPPLE, WAVE, TECTONIC;

    companion object {
        /**
         * M = breadth + depth + durability. RIPPLE when M ≤ 3; TECTONIC when M ≥ 7 with breadth ≥ 2 and
         * durability ≥ 2, so a deep but local change never outranks a broad structural one; WAVE otherwise.
         */
        fun of(breadth: Int, depth: Int, durability: Int): Magnitude {
            require(breadth in 0..3 && depth in 0..3 && durability in 0..3) { "levels run 0 to 3" }
            val m = breadth + depth + durability
            return when {
                m <= 3 -> RIPPLE
                m >= 7 && breadth >= 2 && durability >= 2 -> TECTONIC
                else -> WAVE
            }
        }
    }
}

/** §10.3's velocity, shown as text (§17.2). */
enum class Velocity(val label: String) {
    NOW("arrives now"), MONTHS("arrives within months"), YEARS("arrives within years"), DECADES("arrives in a decade or more")
}

/** §10.4's power-player kinds. A PUBLIC_FIGURE is a person acting in a public role (ETH-17). */
enum class PlayerKind { COMPANY, GOVERNMENT, LEGISLATURE, AGENCY, COURT, INTERNATIONAL_BODY, NGO, UNION, PUBLIC_FIGURE, OTHER }

object Vocabulary {
    /** ISO 3166-1's two-letter country codes, as this Java lists them (§10.4, TAX-22). "EU" and "UK" are not among them. */
    val COUNTRIES: Set<String> = java.util.Locale.getISOCountries().toSet()

    /**
     * The work fields of §8.6 that a story can concern, as slugs. The specification names the fields but
     * gives no slugs, so these are the names in kebab case; the twentieth field, "student or not currently
     * working", describes a reader rather than a story and is left out.
     */
    val SECTORS: List<String> = listOf(
        "agriculture-food-production", "construction-skilled-trades", "manufacturing", "retail",
        "food-service-hospitality", "transportation-logistics", "health-care", "education", "finance-insurance",
        "technology-software", "media-arts-entertainment", "government-public-service", "energy-utilities", "legal",
        "real-estate", "personal-care-services", "security-defense", "science-research", "nonprofit-community",
    )

    /** §10.4's affected groups, as its slugs. */
    val GROUPS: List<String> = listOf(
        "workers-manufacturing", "workers-retail", "workers-food-service", "workers-transport", "workers-health",
        "workers-education", "workers-tech", "workers-public-sector", "workers-gig", "workers-agriculture",
        "workers-construction", "workers-creative",
        "students", "parents", "children", "retirees", "caregivers", "low-income-households",
        "renters", "homeowners", "rural-residents", "urban-residents", "coastal-residents", "commuters",
        "consumers", "patients", "drivers", "small-business-owners", "investors", "voters", "migrants",
        "people-with-disabilities",
    )
}
