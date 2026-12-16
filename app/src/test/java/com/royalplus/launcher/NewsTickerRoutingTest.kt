package com.royalplus.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class NewsTickerRoutingTest {
    private fun item(
        title: String,
        category: NewsCategory,
        countryCode: String? = null,
        publishedAtMillis: Long = 1_000L
    ) = NewsItem(
        title = title,
        summary = "",
        sourceName = "Source",
        sourceUrl = "https://example.org/$title",
        category = category,
        priority = NewsPriority.NORMAL,
        imageUrl = null,
        imageCredit = "",
        imageAllowed = false,
        countryCode = countryCode,
        publishedAtMillis = publishedAtMillis,
        expiresAtMillis = 10_000L
    )

    @Test
    fun newsTickerIncludesPoliticalAndLifestyleButExcludesEconomyAndSports() {
        val items = listOf(
            item("political", NewsCategory.NEWS),
            item("lifestyle", NewsCategory.LIFESTYLE),
            item("economy", NewsCategory.ECONOMY),
            item("sports", NewsCategory.SPORTS)
        )

        assertEquals(
            listOf("political", "lifestyle"),
            items.forTicker(NewsTickerChannel.NEWS).map { it.title }
        )
    }

    @Test
    fun economyTickerIncludesOnlyEconomyItems() {
        val items = listOf(
            item("political", NewsCategory.NEWS),
            item("lifestyle", NewsCategory.LIFESTYLE),
            item("economy", NewsCategory.ECONOMY),
            item("sports", NewsCategory.SPORTS)
        )

        assertEquals(
            listOf("economy"),
            items.forTicker(NewsTickerChannel.ECONOMY).map { it.title }
        )
    }

    @Test
    fun sportsTickerFeedContainsOnlySportsUntilSportsUiIsReady() {
        val items = listOf(
            item("political", NewsCategory.NEWS),
            item("economy", NewsCategory.ECONOMY),
            item("sports", NewsCategory.SPORTS),
            item("lifestyle", NewsCategory.LIFESTYLE)
        )

        assertEquals(
            listOf("sports"),
            items.forTicker(NewsTickerChannel.SPORTS).map { it.title }
        )
    }

    @Test
    fun eachChannelKeepsSyriaThenArabThenInternationalPriority() {
        val items = listOf(
            item("international", NewsCategory.NEWS, "US", 3_000L),
            item("arab", NewsCategory.NEWS, "LB", 2_000L),
            item("syria", NewsCategory.NEWS, "SY", 1_000L)
        )

        assertEquals(
            listOf("syria", "arab", "international"),
            items.forTicker(NewsTickerChannel.NEWS).map { it.title }
        )
    }
}
