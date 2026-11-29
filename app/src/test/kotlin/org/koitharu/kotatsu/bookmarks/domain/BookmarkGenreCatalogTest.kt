package org.koitharu.kotatsu.bookmarks.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.bookmarks.ui.buildBookmarksScreenState
import org.koitharu.kotatsu.core.model.TestMangaSource
import org.koitharu.kotatsu.list.ui.model.EmptyState
import org.koitharu.kotatsu.list.ui.model.ListHeader
import org.koitharu.kotatsu.parsers.model.ContentType
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.MangaTag
import java.time.Instant
import org.koitharu.kotatsu.parsers.model.ParserMangaSource

class BookmarkGenreCatalogTest {

	private class LocaleSource(
		name: String,
		title: String,
		locale: String,
	) : ParserMangaSource(name, title, locale, ContentType.MANGA, false)

	@Test
	fun multilingualActionSynonymsMapToSingleCanonicalGenre() {
		val variants = listOf(
			"Action",
			"Aksiyon",
			"AKSİYON",
			"Acción",
			"Ação",
			"Aksi",
			"Akcja",
			"Azione",
			"Экшен",
			"Боевик",
			"أكشن",
			"Hành động",
			"アクション",
			"액션",
		)
		for (label in variants) {
			assertEquals(
				"Failed for variant: $label",
				CanonicalGenre.ACTION.id,
				BookmarkGenreCatalog.resolveGenreKey(label),
			)
		}
	}

	@Test
	fun turkishSpellingAndDiacriticVariantsMatchEquivalentEnglishGenres() {
		val pairs = listOf(
			"Bilim Kurgu" to "Sci-Fi",
			"Bilim-Kurgu" to "Science Fiction",
			"Bilimkurgu" to "Sci Fi",
			"Dövüş Sanatları" to "Martial Arts",
			"Dovus Sanatlari" to "martial-arts",
			"Günlük Hayat" to "Slice of Life",
			"Yaşamdan Kesitler" to "Slice-of-Life",
			"Okul Hayatı" to "School Life",
			"Doğaüstü" to "Supernatural",
			"Olağanüstü" to "Supernatural",
			"Romantizm" to "Romance",
			"Romantik" to "Rom-Com",
			"Fantezi" to "Fantasy",
			"Fantastik" to "Fantasy",
			"İsekai" to "Isekai",
			"Kıyamet Sonrası" to "Post-Apocalyptic",
			"Zamanda Yolculuk" to "Time Travel",
			"Reenkarnasyon" to "Reincarnation",
			"Gerileme" to "Regression",
			"Süper Güçler" to "Super Power",
			"Şeytanlar" to "Demons",
			"Hayatta Kalma" to "Survival",
			"Tek Bölümlük" to "One-Shot",
			"Yetişkin" to "+18",
			"18+" to "NSFW",
			"R18" to "Mature",
			"Yetişkin İçerik" to "Adult",
			"Sansürsüz" to "Uncensored",
			"Erotik" to "Porn",
			"Porno" to "Erotica",
		)
		for ((trLabel, enLabel) in pairs) {
			assertEquals(
				"Mismatch between '$trLabel' and '$enLabel'",
				BookmarkGenreCatalog.resolveGenreKey(enLabel),
				BookmarkGenreCatalog.resolveGenreKey(trLabel),
			)
		}
	}

	@Test
	fun noisePublishingTagsAreExcluded() {
		val noise = listOf(
			"Full Color",
			"Tam Renkli",
			"Long Strip",
			"Uzun Şerit",
			"Adaptation",
			"Uyarlama",
			"Based on a Web Novel",
			"Ongoing",
			"Devam Ediyor",
			"Completed",
			"Tamamlandı",
		)
		for (tag in noise) {
			assertNull("Expected noise tag '$tag' to be ignored", BookmarkGenreCatalog.resolveGenreKey(tag))
		}
	}

	@Test
	fun slugTagKeyResolvesCanonicalGenreWhileNumericOrUuidKeysDoNotLeak() {
		val bySlugKey = MangaTag(key = "martial-arts", title = "Bilinmeyen Etiket", source = TestMangaSource)
		assertEquals(CanonicalGenre.MARTIAL_ARTS.id, BookmarkGenreCatalog.resolveGenreKey(bySlugKey))

		val numericCustom = MangaTag(key = "42", title = "Dungeon Master", source = TestMangaSource)
		assertEquals("custom:dungeonmaster", BookmarkGenreCatalog.resolveGenreKey(numericCustom))

		val uuidCustom = MangaTag(
			key = "391b0423-d847-456f-aff0-8b0cfc03066b",
			title = "Regression Tower",
			source = TestMangaSource,
		)
		assertEquals("custom:regressiontower", BookmarkGenreCatalog.resolveGenreKey(uuidCustom))
	}

	@Test
	fun customTagsMergeCaseSpacingAndHyphenVariantsAutomatically() {
		val variants = listOf("footjob", "Footjob", "FOOTJOB", "Foot Job", "Foot-Job", "foot_job")
		val resolved = variants.map { BookmarkGenreCatalog.resolveGenreKey(it) }.toSet()
		assertEquals(setOf("custom:footjob"), resolved)

		val m1 = manga(1L, "Series A", TestMangaSource, "footjob")
		val m2 = manga(2L, "Series B", TestMangaSource, "Footjob")
		val m3 = manga(3L, "Series C", TestMangaSource, "Foot Job")
		val collected = BookmarkGenreCatalog.collectGenres(listOf(m1, m2, m3), emptySet())
		assertEquals(1, collected.size)
		assertEquals(3, collected.single().seriesCount)
	}

	@Test
	fun collectGenresMergesLanguagesAndCountsSeriesWithoutDuplicates() {
		val trSource = LocaleSource("TR_SRC", "TR Source", "tr")
		val enSource = LocaleSource("EN_SRC", "EN Source", "en")
		val esSource = LocaleSource("ES_SRC", "ES Source", "es")

		val m1 = manga(1L, "Solo TR", trSource, "Aksiyon", "Fantezi", "Full Color")
		val m2 = manga(2L, "Solo EN", enSource, "Action", "Adventure")
		val m3 = manga(3L, "Dual Tagged", enSource, "Action", "Aksiyon", "Webtoon")
		val m4 = manga(4L, "Solo ES", esSource, "Acción", "Comedia")

		val genres = BookmarkGenreCatalog.collectGenres(
			mangas = listOf(m1, m2, m3, m4),
			selectedKeys = setOf(CanonicalGenre.ACTION.id),
			resources = null,
			preferredLanguage = "tr",
		)

		val action = genres.first { it.key == CanonicalGenre.ACTION.id }
		assertEquals(4, action.seriesCount)
		assertTrue(action.isSelected)
		assertTrue("Aksiyon" in action.searchAliases)
		assertTrue("Action" in action.searchAliases)
		assertTrue("Acción" in action.searchAliases)

		// Secondary format ("Webtoon") should come after primary genres even with same or higher count.
		val webtoonIndex = genres.indexOfFirst { it.key == CanonicalGenre.WEBTOON.id }
		val fantasyIndex = genres.indexOfFirst { it.key == CanonicalGenre.FANTASY.id }
		assertTrue(fantasyIndex in 0 until webtoonIndex)

		// Preferred source title applies when preferredLanguage is neither tr nor en.
		val spanishDisplay = BookmarkGenreCatalog.collectGenres(
			mangas = listOf(m1, m4),
			selectedKeys = emptySet(),
			resources = null,
			preferredLanguage = "es",
		).first { it.key == CanonicalGenre.ACTION.id }
		assertEquals("Acción", spanishDisplay.title)
	}

	@Test
	fun bookmarkScreenStateFiltersAcrossLanguagesAndCombinesWithSearch() {
		val trAction = manga(1L, "Türkçe Seri", TestMangaSource, "Aksiyon", "Fantezi")
		val enAction = manga(2L, "English Series", TestMangaSource, "Action", "Komedi")
		val esAction = manga(3L, "Spanish Series", TestMangaSource, "Acción", "Fantasía")
		val romanceOnly = manga(4L, "Romance Series", TestMangaSource, "Romantizm")

		val rawMap = linkedMapOf(
			trAction to listOf(bookmark(trAction, 101L, 4000L)),
			enAction to listOf(bookmark(enAction, 102L, 3000L)),
			esAction to listOf(bookmark(esAction, 103L, 2000L)),
			romanceOnly to listOf(bookmark(romanceOnly, 104L, 1000L)),
		)

		// Selecting Action should return TR, EN, and ES action series, excluding Romance.
		val actionOnly = buildBookmarksScreenState(
			rawMap = rawMap,
			rawQuery = "",
			order = BookmarkSortOrder.CREATED_DESC,
			genreFilter = setOf(CanonicalGenre.ACTION.id),
			resources = null,
			preferredLanguage = "tr",
		)
		assertEquals(
			listOf("Türkçe Seri", "English Series", "Spanish Series"),
			actionOnly.visibleByManga.keys.map { it.title },
		)
		assertEquals(3, actionOnly.items.count { it is ListHeader })

		// Combining Action + Fantasy uses intersection (AND) across TR ("Aksiyon"+"Fantezi") and ES ("Acción"+"Fantasía").
		val actionAndFantasy = buildBookmarksScreenState(
			rawMap = rawMap,
			rawQuery = "",
			order = BookmarkSortOrder.CREATED_DESC,
			genreFilter = setOf(CanonicalGenre.ACTION.id, CanonicalGenre.FANTASY.id),
			resources = null,
			preferredLanguage = "tr",
		)
		assertEquals(
			listOf("Türkçe Seri", "Spanish Series"),
			actionAndFantasy.visibleByManga.keys.map { it.title },
		)

		// Combining genre filter + text query.
		val actionAndQuery = buildBookmarksScreenState(
			rawMap = rawMap,
			rawQuery = "Spanish",
			order = BookmarkSortOrder.CREATED_DESC,
			genreFilter = setOf(CanonicalGenre.ACTION.id),
			resources = null,
			preferredLanguage = "tr",
		)
		assertEquals(listOf("Spanish Series"), actionAndQuery.visibleByManga.keys.map { it.title })

		// Unmatched filter preserves available genres and offers Reset filter action.
		val noMatches = buildBookmarksScreenState(
			rawMap = rawMap,
			rawQuery = "",
			order = BookmarkSortOrder.CREATED_DESC,
			genreFilter = setOf(CanonicalGenre.ACTION.id, CanonicalGenre.ROMANCE.id),
			resources = null,
			preferredLanguage = "tr",
		)
		assertTrue(noMatches.visibleByManga.isEmpty())
		assertTrue(noMatches.hasAnyBookmarks)
		assertFalse(noMatches.genreState.genres.isEmpty())
		val emptyState = noMatches.items.single() as EmptyState
		assertEquals(R.string.reset_filter, emptyState.actionStringRes)
	}

	private fun manga(
		id: Long,
		title: String,
		source: MangaSource,
		vararg tagTitles: String,
	) = Manga(
		id = id,
		title = title,
		altTitles = emptySet(),
		url = "/$id",
		publicUrl = "https://example.com/$id",
		rating = -1f,
		contentRating = null,
		coverUrl = null,
		tags = tagTitles.mapTo(LinkedHashSet()) { MangaTag(key = it.lowercase(), title = it, source = source) },
		state = null,
		authors = emptySet(),
		source = source,
		chapters = null,
	)

	private fun bookmark(
		manga: Manga,
		pageId: Long,
		createdAtMillis: Long,
	) = Bookmark(
		manga = manga,
		pageId = pageId,
		chapterId = pageId * 10,
		page = 0,
		scroll = 0,
		imageUrl = "https://example.com/img/$pageId.jpg",
		createdAt = Instant.ofEpochMilli(createdAtMillis),
		percent = 0.5f,
	)
}
