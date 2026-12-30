package com.example.core.database

/**
 * Production Ward 6 area hierarchy (zero fake/demo records!).
 * Real authorized records enter strictly via authorized PDF import or manual entry.
 * Demo Mode uses a completely separate in-memory DemoDataSource.
 */
object SyntheticSeedData {
    val productionAreas = listOf(
        AreaConfigurationEntity(
            areaCode = "W6",
            nameBn = "৬ নং ওয়ার্ড",
            wardNo = "৬ নং ওয়ার্ড",
            descriptionBn = "প্রধান এলাকা — ৬ নং ওয়ার্ড",
            parentAreaCode = null,
            isMainArea = true
        ),
        AreaConfigurationEntity(
            areaCode = "W6-PODUGHAR",
            nameBn = "পদুঘর",
            wardNo = "৬ নং ওয়ার্ড",
            descriptionBn = "৬ নং ওয়ার্ড — পদুঘর উপ-এলাকা",
            parentAreaCode = "W6",
            isMainArea = false
        ),
        AreaConfigurationEntity(
            areaCode = "W6-ULAK",
            nameBn = "উলাক",
            wardNo = "৬ নং ওয়ার্ড",
            descriptionBn = "৬ নং ওয়ার্ড — উলাক উপ-এলাকা",
            parentAreaCode = "W6",
            isMainArea = false
        ),
        AreaConfigurationEntity(
            areaCode = "W6-BARIKHALI",
            nameBn = "বাড়ীখালী",
            wardNo = "৬ নং ওয়ার্ড",
            descriptionBn = "৬ নং ওয়ার্ড — বাড়ীখালী উপ-এলাকা",
            parentAreaCode = "W6",
            isMainArea = false
        )
    )

    // Kept solely for explicit unit/layout test fixtures; NEVER inserted into Production DB.
    val areas = productionAreas

    fun buildRecords(areaMap: Map<String, Long>): List<AuthorizedRecordEntity> {
        // Production Mode NEVER invents fake voter/personal records.
        return emptyList()
    }
}
