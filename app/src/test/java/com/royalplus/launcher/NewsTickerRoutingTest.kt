package com.royalplus.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class NewsTickerRoutingTest {
    private fun item(
        title: String,
        category: NewsCategory,
        countryCode: String? = null,
        publishedAtMillis: Long = 1_000L,
        sourceName: String = "Source",
        publisherName: String = sourceName,
        priority: NewsPriority = NewsPriority.NORMAL,
        url: String = "https://example.org/$title"
    ) = NewsItem(
        title = title,
        summary = "",
        sourceName = sourceName,
        publisherName = publisherName,
        sourceUrl = url,
        category = category,
        priority = priority,
        imageUrl = null,
        imageCredit = "",
        imageAllowed = false,
        countryCode = countryCode,
        publishedAtMillis = publishedAtMillis,
        expiresAtMillis = 10_000L,
        attributionText = "Legal notice for $sourceName"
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
    fun generalNewsSectionExcludesEconomyAndSports() {
        val items = listOf(
            item("news", NewsCategory.NEWS),
            item("lifestyle", NewsCategory.LIFESTYLE),
            item("economy", NewsCategory.ECONOMY),
            item("sports", NewsCategory.SPORTS)
        )

        assertEquals(
            listOf("news", "lifestyle"),
            items.forNewsSection().map { it.title }
        )
    }

    @Test
    fun generalTickerKeepsOnlyOrdinaryStoriesAndLeavesUrgentForTheMainCard() {
        val items = listOf(
            item("ordinary", NewsCategory.NEWS),
            item("urgent", NewsCategory.NEWS, priority = NewsPriority.URGENT),
            item("now", NewsCategory.LIFESTYLE, priority = NewsPriority.NOW),
            item("economy", NewsCategory.ECONOMY)
        )

        assertEquals(
            listOf("ordinary"),
            items.forTicker(NewsTickerChannel.NEWS).map { it.title }
        )
    }

    @Test
    fun tickerRemovesDuplicateHeadlinesFromDifferentPublishers() {
        val items = listOf(
            item("same headline", NewsCategory.NEWS, publisherName = "Publisher A", url = "https://a.example/story"),
            item("same headline", NewsCategory.NEWS, publisherName = "Publisher B", url = "https://b.example/story"),
            item("different headline", NewsCategory.NEWS, url = "https://a.example/other")
        )

        assertEquals(
            listOf("same headline", "different headline"),
            items.forTicker(NewsTickerChannel.NEWS).map { it.title }
        )
    }

    @Test
    fun tickerRemovesDuplicateUrlsEvenWhenHeadlinesDiffer() {
        val items = listOf(
            item("first headline", NewsCategory.NEWS, url = "https://example.org/shared"),
            item("second headline", NewsCategory.NEWS, url = "https://example.org/shared"),
            item("third headline", NewsCategory.NEWS, url = "https://example.org/unique")
        )

        assertEquals(
            listOf("first headline", "third headline"),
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
    fun sportsTickerIncludesOnlySportsItems() {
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
    @Test
    fun sourceDirectoryListsDistinctPublishersForItsOwnSectionOnly() {
        val items = listOf(
            item("news-a", NewsCategory.NEWS, sourceName = "Required legal attribution", publisherName = "Syrian Publisher"),
            item("news-b", NewsCategory.NEWS, sourceName = "Required legal attribution", publisherName = "Syrian Publisher"),
            item("economy", NewsCategory.ECONOMY, sourceName = "Markets Desk"),
            item("sports", NewsCategory.SPORTS, sourceName = "Sports Wire"),
            item("lifestyle", NewsCategory.LIFESTYLE, sourceName = "Culture Desk")
        )

        assertEquals(listOf("Culture Desk", "Syrian Publisher"), items.sourceNamesFor(NewsTickerChannel.NEWS))
        assertEquals(listOf("Markets Desk"), items.sourceNamesFor(NewsTickerChannel.ECONOMY))
        assertEquals(listOf("Sports Wire"), items.sourceNamesFor(NewsTickerChannel.SPORTS))
    }

    @Test
    fun tickerLimitsEachPublisherSoOneFeedCannotDominate() {
        val items = listOf(
            item("a1", NewsCategory.NEWS, sourceName = "Ajel"),
            item("a2", NewsCategory.NEWS, sourceName = "Ajel"),
            item("a3", NewsCategory.NEWS, sourceName = "Ajel"),
            item("a4", NewsCategory.NEWS, sourceName = "Ajel"),
            item("a5", NewsCategory.NEWS, sourceName = "Ajel"),
            item("b1", NewsCategory.NEWS, sourceName = "Syrian outlet")
        )

        val result = items.forTicker(NewsTickerChannel.NEWS)
        assertEquals(5, result.size)
        assertEquals(4, result.count { it.sourceName == "Ajel" })
        assertEquals(1, result.count { it.sourceName == "Syrian outlet" })
    }

    @Test
    fun selectedNewsLanguageIsNormalizedWithoutTranslationOrCrossLanguageFallback() {
        assertEquals("ar", normalizeNewsLanguage("ar"))
        assertEquals("en", normalizeNewsLanguage("en"))
        assertEquals("tr", normalizeNewsLanguage("tr"))
        assertEquals("en", normalizeNewsLanguage("en-GB"))
        assertEquals("tr", normalizeNewsLanguage("tr-TR"))
        assertEquals("ar", normalizeNewsLanguage("unsupported"))
    }

}
