package com.meirkids.tv

/**
 * Where the app looks for a fresher catalog (the daily GitHub Action keeps it current).
 * Override at build time: ./gradlew assembleRelease -PcatalogUrl=https://raw.githubusercontent.com/<you>/<repo>/main/catalog/catalog.tsv
 */
object CatalogConfig {
    val CATALOG_URL: String = BuildConfig.CATALOG_URL
    const val CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000
    const val MIN_SERIES = 30
    const val MIN_EPISODES = 1000
}
