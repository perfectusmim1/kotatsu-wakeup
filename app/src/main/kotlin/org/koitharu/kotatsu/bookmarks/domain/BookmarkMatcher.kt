package org.koitharu.kotatsu.bookmarks.domain

import org.koitharu.kotatsu.bookmarks.data.BookmarkEntity
import org.koitharu.kotatsu.bookmarks.data.toEntity
import org.koitharu.kotatsu.core.model.findSameChapter
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.util.findById
import org.koitharu.kotatsu.parsers.util.nullIfEmpty
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

data class ChapterSnapshot(
	val chapterNumber: Float,
	val chapterVolume: Int,
	val chapterTitle: String?,
	val chapterUrl: String?,
	val chapterBranch: String?,
	val chapterIndex: Int,
	val chaptersCount: Int,
)

object BookmarkMatcher {

	private val SCHEME_HOST_REGEX = Regex("""^[a-z][a-z0-9+.-]*://[^/?#]+""", RegexOption.IGNORE_CASE)
	private val TRAILING_HEX_HASH_REGEX = Regex("""-[0-9a-f]{5,12}$""", RegexOption.IGNORE_CASE)
	private val SEGMENT_EXTENSION_REGEX = Regex("""\.(?:html?|php|aspx?)$""", RegexOption.IGNORE_CASE)
	private val YEAR_SEGMENT_REGEX = Regex("""^(?:19|20)\d{2}$""")
	private val HEX_OR_DIGITS_DASH_REGEX = Regex("""^[0-9a-f-]+$""", RegexOption.IGNORE_CASE)
	private val TITLE_NORMALIZE_REGEX = Regex("""[^\p{L}\p{N}]+""")
	private val DIACRITICS_REGEX = Regex("""\p{Mn}+""")
	private val CHAPTER_NUMBER_REGEX = Regex(
		"""(?:^|(?<![\p{L}\p{N}]))(?:ch(?:apter)?|ep(?:isode)?|bölüm|bolum|part|#)\s*\.?\s*(\d+(?:\.\d+)?)""",
		RegexOption.IGNORE_CASE,
	)
	private val URL_CHAPTER_NUMBER_REGEX = Regex(
		"""(?:^|[/\-_])(?:ch(?:ap(?:ter)?)?|ep(?:isode)?|cap(?:itulo|ítulo)?|bolum|bölüm)[-_.\s]*(\d+(?:[._\-]\d+)?)(?:$|[/\-_?])""",
		RegexOption.IGNORE_CASE,
	)
	private val IMAGE_CHAPTER_NUMBER_REGEX = Regex(
		"""/(?:ch(?:ap(?:ter)?)?|ep(?:isode)?|cap(?:itulo|ítulo)?|bolum|bölüm)[-_.\s]*(\d+(?:[._\-]\d+)?)(?:/|$)""",
		RegexOption.IGNORE_CASE,
	)
	private val CHAPTER_SLUG_SUFFIX_REGEX = Regex("""(?:-(?:eng|en|tr|raw|li|v\d+))+$""", RegexOption.IGNORE_CASE)
	private val NON_IDENTIFYING_QUERY_KEYS = setOf(
		"style",
		"ref",
		"fbclid",
		"gclid",
	)
	private val TRAILING_ACTION_SEGMENTS = setOf(
		"list",
		"info",
		"chapters",
		"index",
		"overview",
	)
	private val GENERIC_PATH_SEGMENTS = setOf(
		"manga",
		"mangas",
		"webtoon",
		"webtoons",
		"serie",
		"series",
		"seri",
		"seriler",
		"comic",
		"comics",
		"manhwa",
		"manhwas",
		"manhua",
		"manhuas",
		"title",
		"titles",
		"read",
		"reader",
		"viewer",
		"view",
		"book",
		"books",
		"hentai",
		"doujin",
		"doujinshi",
		"detail",
		"details",
		"info",
		"list",
		"chapters",
		"chapter",
		"bolum",
		"bolumler",
		"index",
		"home",
		"main",
		"default",
		"gallery",
		"galleries",
		"library",
		"catalog",
		"archive",
		"post",
		"posts",
		"work",
		"works",
		"item",
		"items",
		"project",
		"projects",
		"komik",
		"obra",
		"obras",
		"truyen",
		"content",
		"novel",
		"novels",
		"online",
		"canvas",
		"english",
		"turkish",
		"turkce",
		"mangalar",
		"webtoonlar",
		"read-manga",
		"manga-oku",
		"webtoon-oku",
		"action",
		"romance",
		"fantasy",
		"drama",
		"comedy",
		"horror",
		"unknown",
		"none",
		"null",
	)
	private val GENERIC_PLACEHOLDER_TITLES = setOf(
		"none",
		"null",
		"na",
		"n a",
		"unknown",
		"updating",
		"ongoing",
		"completed",
		"hiatus",
		"dropped",
		"bilinmiyor",
		"belirtilmemis",
		"yok",
		"mevcut degil",
		"guncelleniyor",
		"devam ediyor",
		"tamamlandi",
		"manga",
		"manhwa",
		"manhua",
		"webtoon",
		"comic",
		"comics",
		"doujinshi",
		"hentai",
		"series",
		"seri",
		"untitled",
		"no title",
		"tba",
		"tbd",
	)

	fun extractChapterSnapshot(
		chapters: List<MangaChapter>?,
		chapterId: Long,
	): ChapterSnapshot? {
		if (chapters.isNullOrEmpty()) {
			return null
		}
		val chapter = chapters.findById(chapterId) ?: return null
		val branchChapters = chapters.filter { it.branch == chapter.branch }
		val branchIndex = branchChapters.indexOfFirst { it.id == chapterId }
		return ChapterSnapshot(
			chapterNumber = chapter.number,
			chapterVolume = chapter.volume,
			chapterTitle = chapter.title?.nullIfEmpty(),
			chapterUrl = chapter.url.nullIfEmpty(),
			chapterBranch = chapter.branch,
			chapterIndex = branchIndex,
			chaptersCount = branchChapters.size,
		)
	}

	fun BookmarkEntity.withChapterSnapshot(
		chapter: MangaChapter,
		chapters: List<MangaChapter>,
	): BookmarkEntity {
		val branchChapters = chapters.filter { it.branch == chapter.branch }
		val branchIndex = branchChapters.indexOfFirst { it.id == chapter.id }
		return copy(
			chapterId = chapter.id,
			chapterNumber = chapter.number,
			chapterVolume = chapter.volume,
			chapterTitle = chapter.title?.nullIfEmpty() ?: chapterTitle,
			chapterUrl = chapter.url.nullIfEmpty() ?: chapterUrl,
			chapterBranch = chapter.branch,
			chapterIndex = if (branchIndex >= 0) branchIndex else chapterIndex,
			chaptersCount = if (branchChapters.isNotEmpty()) branchChapters.size else chaptersCount,
		)
	}

	fun BookmarkEntity.needsChapterMetadataBackfill(): Boolean {
		return (chapterUrl.isNullOrEmpty() && chapterTitle.isNullOrEmpty() && chapterNumber < 0f) ||
			chapterIndex < 0 ||
			chaptersCount <= 0
	}

	/**
	 * Reconstructs a [MangaChapter] representing a bookmarked chapter even when the remote source
	 * currently returns 0 chapters or no longer exposes that chapter ID.
	 */
	fun reconstructChapter(
		bookmark: Bookmark,
		cachedChapter: MangaChapter? = null,
	): MangaChapter? = reconstructChapter(
		chapterId = bookmark.chapterId,
		chapterTitle = bookmark.chapterTitle,
		chapterNumber = bookmark.chapterNumber,
		chapterVolume = bookmark.chapterVolume,
		chapterUrl = bookmark.chapterUrl,
		chapterBranch = bookmark.chapterBranch,
		imageUrl = bookmark.imageUrl,
		source = bookmark.manga.source,
		cachedChapter = cachedChapter,
	)

	fun reconstructChapter(
		bookmark: BookmarkEntity,
		source: MangaSource,
		cachedChapter: MangaChapter? = null,
	): MangaChapter? = reconstructChapter(
		chapterId = bookmark.chapterId,
		chapterTitle = bookmark.chapterTitle,
		chapterNumber = bookmark.chapterNumber,
		chapterVolume = bookmark.chapterVolume,
		chapterUrl = bookmark.chapterUrl,
		chapterBranch = bookmark.chapterBranch,
		imageUrl = bookmark.imageUrl,
		source = source,
		cachedChapter = cachedChapter,
	)

	private fun reconstructChapter(
		chapterId: Long,
		chapterTitle: String?,
		chapterNumber: Float,
		chapterVolume: Int,
		chapterUrl: String?,
		chapterBranch: String?,
		imageUrl: String?,
		source: MangaSource,
		cachedChapter: MangaChapter?,
	): MangaChapter? {
		if (cachedChapter != null) {
			return cachedChapter
		}
		val knownTitle = chapterTitle?.nullIfEmpty()
		val knownUrl = chapterUrl?.nullIfEmpty()
		val knownVolume = chapterVolume.coerceAtLeast(0)
		val effectiveNumber = chapterNumber.takeIf { it > 0f }
			?: knownTitle?.let(::extractChapterNumber)
			?: knownUrl?.let(::extractChapterNumberFromUrl)
			?: extractChapterNumberFromImageUrl(imageUrl)
		if (knownTitle == null && effectiveNumber == null && knownVolume <= 0 && knownUrl == null) {
			return null
		}
		return MangaChapter(
			id = chapterId,
			title = knownTitle,
			number = effectiveNumber ?: 0f,
			volume = knownVolume,
			url = knownUrl.orEmpty(),
			scanlator = null,
			uploadDate = 0L,
			branch = chapterBranch,
			source = source,
		)
	}

	/**
	 * Resolves the best chapter to display for [bookmark] in the Bookmarks UI:
	 * 1) Direct match in [liveChapters]
	 * 2) Healed match in [liveChapters] via [findMatchingChapter] (when chapter IDs drifted)
	 * 3) Cached DB chapter from [cachedChaptersById]
	 * 4) Reconstructed chapter from [bookmark]'s own saved metadata or legacy image URL
	 */
	fun resolveDisplayChapter(
		bookmark: Bookmark,
		liveChapters: List<MangaChapter>,
		cachedChaptersById: Map<Long, MangaChapter> = emptyMap(),
		preferredBranch: String? = null,
	): MangaChapter? {
		if (liveChapters.isNotEmpty()) {
			liveChapters.findById(bookmark.chapterId)?.let { return it }
			findMatchingChapter(
				bookmark = bookmark.toEntity(),
				cachedChapter = cachedChaptersById[bookmark.chapterId],
				newChapters = liveChapters,
				preferredBranch = preferredBranch,
			)?.let { return it }
		}
		return reconstructChapter(bookmark, cachedChaptersById[bookmark.chapterId])
	}

	fun isSameSeriesOnSameSource(stored: Manga, candidate: Manga): Boolean {
		if (stored.source.name != candidate.source.name) {
			return false
		}
		if (stored.id == candidate.id) {
			return true
		}

		val storedUrlRef = parseSeriesRef(stored.url)
		val candidateUrlRef = parseSeriesRef(candidate.url)
		val storedPublicRef = parseSeriesRef(stored.publicUrl)
		val candidatePublicRef = parseSeriesRef(candidate.publicUrl)

		// 1. Direct primary URL equality (handles scheme, www/mirror host, trailing slash, ?style=list drift).
		if (storedUrlRef != null && candidateUrlRef != null && storedUrlRef.fullKey == candidateUrlRef.fullKey) {
			return !storedUrlRef.isAmbiguousGenericRef()
		}

		// Explicit URL/ID contradiction within the same source URL structure (e.g. /books/101 vs /books/202,
		// /webtoon/list?titleId=101 vs ?titleId=202, /manga/a vs /manga/b, /2024/05/a.html vs /2024/09/b.html).
		val urlContradiction = hasDirectRefContradiction(storedUrlRef, candidateUrlRef) ||
			hasDirectRefContradiction(storedPublicRef, candidatePublicRef)

		// 2. Public/cross URL equality when not contradicted by distinct primary URLs.
		val storedRefs = listOfNotNull(storedUrlRef, storedPublicRef).distinctBy { it.fullKey }
		val candidateRefs = listOfNotNull(candidateUrlRef, candidatePublicRef).distinctBy { it.fullKey }
		if (!urlContradiction && storedRefs.isNotEmpty() && candidateRefs.isNotEmpty()) {
			val hasExactPublicOrCrossMatch = storedRefs.any { s ->
				!s.isAmbiguousGenericRef() && candidateRefs.any { c -> c.fullKey == s.fullKey }
			}
			if (hasExactPublicOrCrossMatch) {
				return true
			}
		}

		val storedPrimary = normalizeTitle(stored.title)
		val candidatePrimary = normalizeTitle(candidate.title)
		val primaryTitleMatches = storedPrimary.length >= 3 &&
			storedPrimary == candidatePrimary &&
			!isGenericPlaceholderTitle(storedPrimary)
		val storedAltTitles = collectNormalizedAltTitles(stored.altTitles)
		val candidateAltTitles = collectNormalizedAltTitles(candidate.altTitles)
		val reliableAltMatch = !primaryTitleMatches && (
			(storedPrimary.length >= 4 && !isGenericPlaceholderTitle(storedPrimary) && storedPrimary in candidateAltTitles) ||
				(candidatePrimary.length >= 4 && !isGenericPlaceholderTitle(candidatePrimary) && candidatePrimary in storedAltTitles)
			)
		val titlesMatch = primaryTitleMatches || reliableAltMatch

		// 3. Path-prefix / trailing-hash migration (e.g. /webtoon/secret-class/ -> /serie/secret-class-8f2a1c/).
		// Requires BOTH matching series-specific leaf slug AND matching title, with no conflicting numeric/query IDs.
		if (titlesMatch && !urlContradiction) {
			val storedSlugs = storedRefs.mapNotNull(::extractLeafSeriesSlug).toSet()
			val candidateSlugs = candidateRefs.mapNotNull(::extractLeafSeriesSlug).toSet()
			if (storedSlugs.isNotEmpty() && candidateSlugs.isNotEmpty()) {
				val exactSlugMatch = storedSlugs.any { it in candidateSlugs }
				val baseSlugMatch = exactSlugMatch || run {
					val storedBase = storedSlugs.mapNotNull(::stripSpecificWordHash).toSet()
					val candidateBase = candidateSlugs.mapNotNull(::stripSpecificWordHash).toSet()
					storedBase.any { it in candidateBase }
				}
				if (baseSlugMatch && !hasIncompatibleSameStructureIds(storedUrlRef, candidateUrlRef)) {
					return true
				}
			}
		}

		// 4. Primary title match ONLY when URL structure genuinely migrated (no conflicting same-template IDs/slugs
		//    and no distinct numeric/query IDs).
		if (
			primaryTitleMatches &&
			!urlContradiction &&
			!hasDistinctIdentifyingIds(storedUrlRef, candidateUrlRef) &&
			!hasDistinctIdentifyingIds(storedPublicRef, candidatePublicRef)
		) {
			return true
		}

		return false
	}

	fun findMatchingChapter(
		bookmark: BookmarkEntity,
		cachedChapter: MangaChapter?,
		newChapters: List<MangaChapter>,
		preferredBranch: String? = null,
	): MangaChapter? {
		if (newChapters.isEmpty()) {
			return null
		}
		newChapters.findById(bookmark.chapterId)?.let { return it }

		val knownUrl = cachedChapter?.url?.nullIfEmpty() ?: bookmark.chapterUrl?.nullIfEmpty()
		val knownTitle = cachedChapter?.title?.nullIfEmpty() ?: bookmark.chapterTitle?.nullIfEmpty()
		val knownNumber = cachedChapter?.number?.takeIf { it > 0f }
			?: bookmark.chapterNumber.takeIf { it > 0f }
			?: -1f
		val knownVolume = cachedChapter?.volume?.takeIf { it > 0 }
			?: bookmark.chapterVolume.takeIf { it > 0 }
			?: 0
		val knownBranch = cachedChapter?.branch ?: bookmark.chapterBranch
		val knownIndex = bookmark.chapterIndex
		val knownCount = bookmark.chaptersCount

		val sameBranchPool = newChapters.filter { it.branch == knownBranch }
		val singleBranchPool = if (newChapters.hasSingleBranch()) newChapters else emptyList()
		val preferredPool = if (preferredBranch != null) {
			newChapters.filter { it.branch == preferredBranch }.ifEmpty { newChapters }
		} else {
			newChapters
		}
		val primaryPool = sameBranchPool.ifEmpty { singleBranchPool }

		// Tier 1a: Exact normalized chapter URL match (handles host/www/query/trailing-slash drift)
		val normKnownUrl = knownUrl?.let(::normalizeChapterUrl)?.nullIfEmpty()
		if (normKnownUrl != null) {
			primaryPool.singleOrNull { normalizeChapterUrl(it.url) == normKnownUrl }?.let { return it }
			newChapters.singleOrNull { normalizeChapterUrl(it.url) == normKnownUrl }?.let { return it }
		}

		// Tier 1b: Chapter URL last path segment slug match (handles /webtoon/<slug>/ch-1 -> /serie/<slug>-<hash>/ch-1)
		val knownRef = knownUrl?.let(::parseSeriesRef)
		val knownSlug = knownRef
			?.takeIf { it.query.isEmpty() && it.fragment.isEmpty() }
			?.let { extractChapterUrlSlug(knownUrl) }
			?.nullIfEmpty()
		if (knownSlug != null) {
			primaryPool.singleOrNull { extractChapterUrlSlug(it.url) == knownSlug }?.let { return it }
			preferredPool.singleOrNull { extractChapterUrlSlug(it.url) == knownSlug }?.let { return it }
			newChapters.singleOrNull { extractChapterUrlSlug(it.url) == knownSlug }?.let { return it }

			val strippedKnownSlug = stripChapterSlugSuffix(knownSlug)
			if (strippedKnownSlug.isNotEmpty() && strippedKnownSlug != knownSlug) {
				primaryPool.singleOrNull { stripChapterSlugSuffix(extractChapterUrlSlug(it.url)) == strippedKnownSlug }
					?.let { return it }
				preferredPool.singleOrNull { stripChapterSlugSuffix(extractChapterUrlSlug(it.url)) == strippedKnownSlug }
					?.let { return it }
			}
		}

		// Tier 1c: Upstream findSameChapter using cachedChapter or reconstructed synthetic chapter
		val referenceChapter = cachedChapter ?: if (knownUrl != null || knownTitle != null || knownNumber > 0f) {
			MangaChapter(
				id = bookmark.chapterId,
				title = knownTitle,
				number = if (knownNumber > 0f) knownNumber else 0f,
				volume = knownVolume,
				url = knownUrl.orEmpty(),
				scanlator = null,
				uploadDate = 0L,
				branch = knownBranch,
				source = newChapters.first().source,
			)
		} else {
			null
		}
		if (referenceChapter != null) {
			newChapters.findSameChapter(referenceChapter)?.let { return it }
		}

		// Tier 1d: Chapter number + volume (from explicit number, title, or URL)
		val normKnownTitle = normalizeTitle(knownTitle)
		val effectiveNumber = knownNumber.takeIf { it > 0f }
			?: knownTitle?.let(::extractChapterNumber)
			?: knownUrl?.let(::extractChapterNumberFromUrl)
		if (effectiveNumber != null && effectiveNumber > 0f) {
			matchByNumber(primaryPool, effectiveNumber, knownVolume, normKnownTitle)?.let { return it }
			if (preferredPool !== primaryPool) {
				matchByNumber(preferredPool, effectiveNumber, knownVolume, normKnownTitle)?.let { return it }
			}
			if (newChapters !== primaryPool && newChapters !== preferredPool) {
				matchByNumber(newChapters, effectiveNumber, knownVolume, normKnownTitle)?.let { return it }
			}
		}

		// Tier 1e: Normalized chapter title match
		if (normKnownTitle.isNotEmpty()) {
			matchByTitle(primaryPool, normKnownTitle, knownVolume)?.let { return it }
			if (preferredPool !== primaryPool) {
				matchByTitle(preferredPool, normKnownTitle, knownVolume)?.let { return it }
			}
			if (newChapters !== primaryPool && newChapters !== preferredPool) {
				matchByTitle(newChapters, normKnownTitle, knownVolume)?.let { return it }
			}
		}

		// Tier 1f: Exact saved chapter index when branch chapter count is unchanged
		if (knownIndex >= 0 && knownCount > 0) {
			val indexPool = primaryPool.ifEmpty { preferredPool }
			if (indexPool.size == knownCount && knownIndex in indexPool.indices) {
				return indexPool[knownIndex]
			}
		}

		// Tier 2a: Legacy recovery from bookmark imageUrl path segment (e.g. .../chapter-42/05.jpg)
		val imageChapterNumber = extractChapterNumberFromImageUrl(bookmark.imageUrl)
		if (imageChapterNumber != null && imageChapterNumber > 0f) {
			val recoveryPool = sameBranchPool.ifEmpty { preferredPool }
			val byImageNum = matchByNumber(recoveryPool, imageChapterNumber, knownVolume, "")
			if (byImageNum != null) {
				if (isConsistentWithPercent(byImageNum, recoveryPool, bookmark.percent)) {
					return byImageNum
				}
			}
		}

		// Tier 2b: Legacy recovery from saved reading percent (exact when chapter count is unchanged)
		if (bookmark.percent.isFinite() && bookmark.percent >= 0f && bookmark.percent <= 1.01f) {
			val clampedPercent = bookmark.percent.coerceIn(0f, 1f)
			val recoveryPool = sameBranchPool.ifEmpty { preferredPool }
			if (recoveryPool.isNotEmpty()) {
				val suspiciouslyTruncated = when {
					knownCount > 0 -> recoveryPool.size < (knownCount * 0.75).toInt().coerceAtLeast(1)
					else -> recoveryPool.size < 2 && clampedPercent > 0f && clampedPercent < 0.5f
				}
				if (!suspiciouslyTruncated) {
					val idx = estimateChapterIndexFromPercent(clampedPercent, recoveryPool.size)
					return recoveryPool[idx]
				}
			}
		}

		return null
	}

	internal fun estimateChapterIndexFromPercent(percent: Float, chaptersCount: Int): Int {
		if (chaptersCount <= 1 || percent <= 0f) {
			return 0
		}
		if (percent >= 1f) {
			return chaptersCount - 1
		}
		return (ceil(percent.toDouble() * chaptersCount - 1e-4).toInt() - 1)
			.coerceIn(0, chaptersCount - 1)
	}

	internal fun normalizeSeriesPath(raw: String?): String {
		if (raw.isNullOrBlank()) return ""
		var s = raw.trim()
		s = SCHEME_HOST_REGEX.replace(s, "")
		s = s.substringBefore('?').substringBefore('#')
		s = s.trim().trim('/').lowercase(Locale.ROOT)
		return s
	}

	private data class ParsedSeriesRef(
		val fullKey: String,
		val path: String,
		val segments: List<String>,
		val query: String,
		val fragment: String,
	) {
		fun isAmbiguousGenericRef(): Boolean {
			if (query.isNotEmpty() || fragment.isNotEmpty()) {
				return false
			}
			if (segments.size != 1) {
				return false
			}
			val seg = segments[0]
			val base = SEGMENT_EXTENSION_REGEX.replace(seg, "")
			return seg in GENERIC_PATH_SEGMENTS || base in GENERIC_PATH_SEGMENTS
		}
	}

	private fun parseSeriesRef(raw: String?): ParsedSeriesRef? {
		if (raw.isNullOrBlank()) return null
		val withoutHost = SCHEME_HOST_REGEX.replace(raw.trim(), "")
		val beforeFragment = withoutHost.substringBefore('#')
		val rawFragment = withoutHost.substringAfter('#', "").trim().lowercase(Locale.ROOT)
		val rawPath = beforeFragment.substringBefore('?')
		val rawQuery = beforeFragment.substringAfter('?', "")

		val path = rawPath.trim().trim('/').lowercase(Locale.ROOT)
		val segments = if (path.isEmpty()) {
			emptyList()
		} else {
			path.split('/').filter { it.isNotEmpty() }
		}

		val query = normalizeIdentifyingQuery(rawQuery)
		val fragment = when {
			rawFragment.isEmpty() -> ""
			'=' in rawFragment -> rawFragment
			path.isEmpty() && query.isEmpty() -> rawFragment
			else -> ""
		}

		if (path.isEmpty() && query.isEmpty() && fragment.isEmpty()) {
			return null
		}

		val fullKey = buildString {
			append(path)
			if (query.isNotEmpty()) {
				append('?').append(query)
			}
			if (fragment.isNotEmpty()) {
				append('#').append(fragment)
			}
		}
		return ParsedSeriesRef(
			fullKey = fullKey,
			path = path,
			segments = segments,
			query = query,
			fragment = fragment,
		)
	}

	private fun normalizeIdentifyingQuery(rawQuery: String): String {
		if (rawQuery.isBlank()) return ""
		val kept = rawQuery.split('&')
			.asSequence()
			.map { it.trim() }
			.filter { it.isNotEmpty() }
			.mapNotNull { param ->
				val key = param.substringBefore('=').trim().lowercase(Locale.ROOT)
				if (key.isEmpty() || key in NON_IDENTIFYING_QUERY_KEYS || key.startsWith("utm_")) {
					null
				} else if ('=' in param) {
					val value = param.substringAfter('=').trim().lowercase(Locale.ROOT)
					"$key=$value"
				} else {
					key
				}
			}
			.sorted()
			.toList()
		return kept.joinToString("&")
	}

	private fun extractLeafSeriesSlug(ref: ParsedSeriesRef): String? {
		if (ref.query.isNotEmpty() || ref.fragment.isNotEmpty() || ref.segments.isEmpty()) {
			return null
		}
		var idx = ref.segments.lastIndex
		val lastClean = SEGMENT_EXTENSION_REGEX.replace(ref.segments[idx], "")
		if (idx > 0 && lastClean in TRAILING_ACTION_SEGMENTS) {
			idx--
		}
		val candidate = SEGMENT_EXTENSION_REGEX.replace(ref.segments[idx], "")
		return candidate.takeIf(::isSpecificSeriesSlug)
	}

	private fun isSpecificSeriesSlug(slug: String): Boolean {
		if (slug.length < 4) return false
		if (slug.all(Char::isDigit)) return false
		if (YEAR_SEGMENT_REGEX.matches(slug)) return false
		if (slug in GENERIC_PATH_SEGMENTS) return false
		return true
	}

	private fun stripSpecificWordHash(slug: String): String? {
		val stripped = stripTrailingHash(slug)
		if (stripped == slug) {
			return slug.takeIf(::isSpecificSeriesSlug)
		}
		// Avoid stripping the last block of pure hex/UUID strings (e.g. 11111111-2222-3333-4444-555555555555).
		if (HEX_OR_DIGITS_DASH_REGEX.matches(stripped)) {
			return null
		}
		return stripped.takeIf(::isSpecificSeriesSlug)
	}

	private fun hasDirectRefContradiction(a: ParsedSeriesRef?, b: ParsedSeriesRef?): Boolean {
		if (a == null || b == null) return false

		// Same path or shared identifying query/fragment key with conflicting values
		// (e.g. /webtoon/list?titleId=1 vs ?titleId=2, /en/a/list?title_no=1 vs /en/b/list?title_no=2).
		if (a.path == b.path) {
			if (a.query.isNotEmpty() && b.query.isNotEmpty() && a.query != b.query) {
				return true
			}
			if (a.fragment.isNotEmpty() && b.fragment.isNotEmpty() && a.fragment != b.fragment) {
				return true
			}
			if ((a.query != b.query || a.fragment != b.fragment) && (a.path.isEmpty() || a.isAmbiguousGenericRef())) {
				return true
			}
			return false
		} else {
			if (hasConflictingKeyValueParam(a.query, b.query) || hasConflictingKeyValueParam(a.fragment, b.fragment)) {
				return true
			}
		}

		// If either side uses an empty/generic query-driven path (e.g. /webtoon/list?titleId=1 vs /webtoon/1),
		// don't reject purely on path segment differences.
		if (
			(a.query.isNotEmpty() || a.fragment.isNotEmpty()) && a.isAmbiguousGenericRef() ||
			(b.query.isNotEmpty() || b.fragment.isNotEmpty()) && b.isAmbiguousGenericRef()
		) {
			return false
		}

		// Single-segment paths that differ (e.g. "95" vs "679", or distinct UUIDs).
		if (a.segments.size == 1 && b.segments.size == 1) {
			val sa = a.segments[0]
			val sb = b.segments[0]
			if (sa != sb) {
				val ba = stripSpecificWordHash(sa)
				val bb = stripSpecificWordHash(sb)
				if (ba == null || bb == null || ba != bb) {
					return true
				}
			}
			return false
		}

		// Same path shape with different leaf IDs/slugs (e.g. /books/101 vs /books/202, /manga/detail/101 vs /manga/detail/202,
		// /seri/a vs /seri/b, /2024/05/post-a.html vs /2024/05/post-b.html).
		if (a.segments.size >= 2 && a.segments.size == b.segments.size) {
			if (a.segments.dropLast(1) == b.segments.dropLast(1)) {
				val la = SEGMENT_EXTENSION_REGEX.replace(a.segments.last(), "")
				val lb = SEGMENT_EXTENSION_REGEX.replace(b.segments.last(), "")
				if (la != lb) {
					// Allow same numeric ID with updated SEO slug (e.g. /manga/101/old-slug -> /manga/101/new-slug).
					val isSameNumericIdSlugRename = a.segments.size == 3 &&
						!YEAR_SEGMENT_REGEX.matches(a.segments[0]) &&
						!YEAR_SEGMENT_REGEX.matches(a.segments[1]) &&
						a.segments[1].all(Char::isDigit)
					if (isSameNumericIdSlugRename) {
						return false
					}
					val ba = stripSpecificWordHash(la)
					val bb = stripSpecificWordHash(lb)
					if (ba == null || bb == null || ba != bb) {
						return true
					}
				}
				return false
			}
			// Date-based posts (e.g. /2023/05/a.html vs /2024/09/b.html) with different slugs.
			if (YEAR_SEGMENT_REGEX.matches(a.segments[0]) && YEAR_SEGMENT_REGEX.matches(b.segments[0])) {
				val la = SEGMENT_EXTENSION_REGEX.replace(a.segments.last(), "")
				val lb = SEGMENT_EXTENSION_REGEX.replace(b.segments.last(), "")
				if (la != lb) {
					return true
				}
			}
			// /prefix/<id1>/<slug1> vs /prefix/<id2>/<slug2> with distinct numeric IDs.
			if (hasIncompatibleSameStructureIds(a, b)) {
				return true
			}
		}

		return false
	}

	private fun hasConflictingKeyValueParam(rawA: String, rawB: String): Boolean {
		if (rawA.isEmpty() || rawB.isEmpty()) return false
		val mapA = parseKeyValuePairs(rawA)
		val mapB = parseKeyValuePairs(rawB)
		if (mapA.isEmpty() || mapB.isEmpty()) return false
		for ((key, valA) in mapA) {
			val valB = mapB[key]
			if (valB != null && valB != valA) {
				return true
			}
		}
		return false
	}

	private fun parseKeyValuePairs(raw: String): Map<String, String> {
		val result = HashMap<String, String>(4)
		for (part in raw.split('&')) {
			if ('=' !in part) continue
			val key = part.substringBefore('=')
			val value = part.substringAfter('=')
			if (key.isNotEmpty() && value.isNotEmpty()) {
				result[key] = value
			}
		}
		return result
	}

	private fun hasIncompatibleSameStructureIds(a: ParsedSeriesRef?, b: ParsedSeriesRef?): Boolean {
		if (a == null || b == null) return false
		if (a.segments.size >= 3 && a.segments.size == b.segments.size && a.segments.first() == b.segments.first()) {
			for (i in 1 until a.segments.lastIndex) {
				val sa = a.segments[i]
				val sb = b.segments[i]
				if (sa.all(Char::isDigit) && sb.all(Char::isDigit) && sa != sb) {
					return true
				}
			}
		}
		return false
	}

	private fun hasDistinctIdentifyingIds(a: ParsedSeriesRef?, b: ParsedSeriesRef?): Boolean {
		if (a == null || b == null) return false
		val aNumericLeaf = a.segments.lastOrNull()?.takeIf { it.all(Char::isDigit) }
		val bNumericLeaf = b.segments.lastOrNull()?.takeIf { it.all(Char::isDigit) }
		if (aNumericLeaf != null && bNumericLeaf != null && aNumericLeaf != bNumericLeaf) {
			return true
		}
		return false
	}

	internal fun stripTrailingHash(slug: String): String {
		return TRAILING_HEX_HASH_REGEX.replace(slug, "")
	}

	internal fun normalizeChapterUrl(raw: String?): String {
		return parseSeriesRef(raw)?.fullKey ?: normalizeSeriesPath(raw)
	}

	internal fun extractChapterUrlSlug(raw: String?): String {
		val path = normalizeSeriesPath(raw)
		if (path.isEmpty()) return ""
		return path.substringAfterLast('/')
	}

	internal fun normalizeTitle(raw: String?): String {
		if (raw.isNullOrBlank()) return ""
		val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFKC)
		val withoutDiacritics = DIACRITICS_REGEX.replace(decomposed, "")
		return TITLE_NORMALIZE_REGEX.replace(withoutDiacritics.lowercase(Locale.ROOT), " ").trim()
	}

	internal fun extractChapterNumber(title: String?): Float? {
		if (title.isNullOrBlank()) return null
		return CHAPTER_NUMBER_REGEX.find(title)?.groupValues?.getOrNull(1)?.toFloatOrNull()
	}

	internal fun extractChapterNumberFromUrl(url: String?): Float? {
		val path = normalizeSeriesPath(url)
		if (path.isEmpty()) return null
		val raw = URL_CHAPTER_NUMBER_REGEX.find(path)?.groupValues?.getOrNull(1) ?: return null
		return parseChapterFloat(raw)
	}

	internal fun extractChapterNumberFromImageUrl(imageUrl: String?): Float? {
		if (imageUrl.isNullOrBlank()) return null
		val path = "/" + normalizeSeriesPath(imageUrl)
		val raw = IMAGE_CHAPTER_NUMBER_REGEX.find(path)?.groupValues?.getOrNull(1) ?: return null
		return parseChapterFloat(raw)
	}

	private fun parseChapterFloat(raw: String): Float? {
		val normalized = raw.replace('_', '.').replace('-', '.')
		if (normalized.count { it == '.' } > 1) return null
		return normalized.toFloatOrNull()
	}

	private fun stripChapterSlugSuffix(slug: String): String {
		return CHAPTER_SLUG_SUFFIX_REGEX.replace(slug, "")
	}

	private fun matchByNumber(
		pool: List<MangaChapter>,
		targetNumber: Float,
		targetVolume: Int,
		normTargetTitle: String,
	): MangaChapter? {
		if (pool.isEmpty()) return null
		val exactNumber = pool.filter { it.number == targetNumber }
		if (exactNumber.size == 1) return exactNumber.first()
		if (exactNumber.size > 1) {
			if (targetVolume > 0) {
				exactNumber.singleOrNull { it.volume == targetVolume }?.let { return it }
			}
			if (normTargetTitle.isNotEmpty()) {
				exactNumber.singleOrNull { normalizeTitle(it.title) == normTargetTitle }?.let { return it }
			}
			return null
		}
		val byParsedTitleOrUrl = pool.filter { ch ->
			extractChapterNumber(ch.title) == targetNumber ||
				extractChapterNumberFromUrl(ch.url) == targetNumber
		}
		if (byParsedTitleOrUrl.size == 1) return byParsedTitleOrUrl.first()
		if (byParsedTitleOrUrl.size > 1) {
			if (targetVolume > 0) {
				byParsedTitleOrUrl.singleOrNull { it.volume == targetVolume }?.let { return it }
			}
			if (normTargetTitle.isNotEmpty()) {
				byParsedTitleOrUrl.singleOrNull { normalizeTitle(it.title) == normTargetTitle }?.let { return it }
			}
		}
		return null
	}

	private fun matchByTitle(
		pool: List<MangaChapter>,
		normTitle: String,
		targetVolume: Int,
	): MangaChapter? {
		if (pool.isEmpty() || normTitle.isEmpty()) return null
		val byTitle = pool.filter { normalizeTitle(it.title) == normTitle }
		if (byTitle.size == 1) return byTitle.first()
		if (byTitle.size > 1 && targetVolume > 0) {
			byTitle.singleOrNull { it.volume == targetVolume }?.let { return it }
		}
		return null
	}

	private fun isConsistentWithPercent(
		candidate: MangaChapter,
		pool: List<MangaChapter>,
		percent: Float,
	): Boolean {
		if (!percent.isFinite() || percent < 0f || percent > 1.01f || pool.size < 4) {
			return true
		}
		val candidateIdx = pool.indexOfFirst { it.id == candidate.id }
		if (candidateIdx < 0) {
			return false
		}
		val expectedIdx = estimateChapterIndexFromPercent(percent.coerceIn(0f, 1f), pool.size)
		val tolerance = maxOf(4, pool.size / 5)
		return abs(candidateIdx - expectedIdx) <= tolerance
	}

	private fun isGenericPlaceholderTitle(normalizedTitle: String): Boolean {
		return normalizedTitle in GENERIC_PLACEHOLDER_TITLES
	}

	private fun collectNormalizedAltTitles(altTitles: Set<String>): Set<String> {
		if (altTitles.isEmpty()) return emptySet()
		val result = LinkedHashSet<String>(altTitles.size)
		for (alt in altTitles) {
			val normalized = normalizeTitle(alt)
			if (normalized.length >= 4 && !isGenericPlaceholderTitle(normalized)) {
				result.add(normalized)
			}
		}
		return result
	}

	private fun List<MangaChapter>.hasSingleBranch(): Boolean {
		if (isEmpty()) return true
		val firstBranch = first().branch
		return all { it.branch == firstBranch }
	}
}
