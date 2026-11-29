package org.koitharu.kotatsu.bookmarks.ui

import android.content.Context
import android.content.res.Resources
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.plus
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.bookmarks.domain.Bookmark
import org.koitharu.kotatsu.bookmarks.domain.BookmarkGenreCatalog
import org.koitharu.kotatsu.bookmarks.domain.BookmarkGenreOption
import org.koitharu.kotatsu.bookmarks.domain.BookmarkMatcher
import org.koitharu.kotatsu.bookmarks.domain.BookmarkSortOrder
import org.koitharu.kotatsu.bookmarks.domain.BookmarksRepository
import org.koitharu.kotatsu.bookmarks.domain.matchesBookmarkQuery
import org.koitharu.kotatsu.bookmarks.domain.pickRandomBookmark
import org.koitharu.kotatsu.bookmarks.domain.resolveBookmarkDownloadChapterIds
import org.koitharu.kotatsu.bookmarks.domain.sortedByOrder
import org.koitharu.kotatsu.core.LocalizedAppContext
import org.koitharu.kotatsu.core.model.getLocalizedTitle
import org.koitharu.kotatsu.core.ui.BaseViewModel
import org.koitharu.kotatsu.core.ui.util.ReversibleAction
import org.koitharu.kotatsu.core.util.ext.MutableEventFlow
import org.koitharu.kotatsu.core.util.ext.call
import org.koitharu.kotatsu.download.ui.worker.DownloadTask
import org.koitharu.kotatsu.download.ui.worker.DownloadWorker
import org.koitharu.kotatsu.list.ui.model.EmptyState
import org.koitharu.kotatsu.list.ui.model.ListHeader
import org.koitharu.kotatsu.list.ui.model.ListModel
import org.koitharu.kotatsu.list.ui.model.LoadingState
import org.koitharu.kotatsu.list.ui.model.toErrorState
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.reader.ui.PageSaveHelper
import java.text.Collator
import javax.inject.Inject

data class BookmarksGenreBarState(
	val genres: List<BookmarkGenreOption> = emptyList(),
	val selectedKeys: Set<String> = emptySet(),
)

internal data class BookmarksScreenState(
	val items: List<ListModel>,
	val visibleByManga: Map<Manga, List<Bookmark>>,
	val hasAnyBookmarks: Boolean,
	val genreState: BookmarksGenreBarState = BookmarksGenreBarState(),
)

@HiltViewModel
class AllBookmarksViewModel @Inject constructor(
	@LocalizedAppContext private val appContext: Context,
	private val repository: BookmarksRepository,
	private val downloadScheduler: DownloadWorker.Scheduler,
) : BaseViewModel() {

	val onActionDone = MutableEventFlow<ReversibleAction>()
	val onDownloadStarted = MutableEventFlow<Unit>()

	val query = MutableStateFlow("")
	val sortOrder = MutableStateFlow(BookmarkSortOrder.CREATED_DESC)
	val selectedGenres = MutableStateFlow<Set<String>>(emptySet())

	private val screenState: StateFlow<BookmarksScreenState> = combine(
		repository.observeBookmarksWithChapters(),
		query,
		sortOrder,
		selectedGenres,
	) { rawMap, rawQuery, order, genreFilter ->
		val preferredLanguage = LocaleListCompat.getAdjustedDefault().get(0)?.language
		buildBookmarksScreenState(
			rawMap = rawMap,
			rawQuery = rawQuery,
			order = order,
			genreFilter = genreFilter,
			resources = appContext.resources,
			preferredLanguage = preferredLanguage,
		)
	}.catch { e ->
		emit(
			BookmarksScreenState(
				items = listOf(e.toErrorState(canRetry = false)),
				visibleByManga = emptyMap(),
				hasAnyBookmarks = false,
			),
		)
	}.stateIn(
		viewModelScope + Dispatchers.Default,
		SharingStarted.Eagerly,
		BookmarksScreenState(
			items = listOf(LoadingState()),
			visibleByManga = emptyMap(),
			hasAnyBookmarks = false,
		),
	)

	val content: StateFlow<List<ListModel>> = screenState
		.map { it.items }
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, listOf(LoadingState()))

	val genreState: StateFlow<BookmarksGenreBarState> = screenState
		.map { it.genreState }
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, BookmarksGenreBarState())

	val hasBookmarks: StateFlow<Boolean> = screenState
		.map { it.hasAnyBookmarks }
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, false)

	val hasVisibleBookmarks: StateFlow<Boolean> = screenState
		.map { state -> state.visibleByManga.values.any { it.isNotEmpty() } }
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, false)

	fun pickRandomBookmark(excludePageId: Long? = null): Bookmark? {
		return screenState.value.visibleByManga.values.flatten().pickRandomBookmark(excludePageId)
	}

	fun setQuery(newQuery: String?) {
		query.value = newQuery?.trim().orEmpty()
	}

	fun setSortOrder(order: BookmarkSortOrder) {
		sortOrder.value = order
	}

	fun toggleGenre(key: String) {
		selectedGenres.update { current ->
			if (key in current) current - key else current + key
		}
	}

	fun clearGenreFilter() {
		selectedGenres.value = emptySet()
	}

	fun clearFilters() {
		query.value = ""
		selectedGenres.value = emptySet()
	}

	fun removeBookmarks(ids: Set<Long>) {
		launchJob(Dispatchers.Default) {
			val handle = repository.removeBookmarks(ids)
			onActionDone.call(ReversibleAction(R.string.bookmarks_removed, handle))
		}
	}

	fun savePages(pageSaveHelper: PageSaveHelper, ids: Set<Long>) {
		launchLoadingJob(Dispatchers.Default) {
			val tasks = content.value.mapNotNull {
				if (it !is Bookmark || it.pageId !in ids) return@mapNotNull null
				PageSaveHelper.Task(
					manga = it.manga,
					chapterId = it.chapterId,
					pageNumber = it.page + 1,
					page = it.toMangaPage(),
				)
			}
			val dest = pageSaveHelper.save(tasks)
			val msg = if (dest.size == 1) R.string.page_saved else R.string.pages_saved
			onActionDone.call(ReversibleAction(msg, null))
		}
	}

	fun downloadBookmarkedChapters(
		selectedIds: Set<Long>?,
		allowMeteredNetwork: Boolean,
		extraNextChapters: Int = 0,
	) {
		launchJob(Dispatchers.Default) {
			val visibleMap = screenState.value.visibleByManga
			val targetGroups: Map<Manga, List<Bookmark>> = if (selectedIds != null) {
				visibleMap.values.asSequence()
					.flatten()
					.filter { it.pageId in selectedIds }
					.groupBy { it.manga }
			} else {
				visibleMap
			}
			val tasks = targetGroups.mapNotNull { (manga, bookmarks) ->
				val chapterIds = resolveBookmarkDownloadChapterIds(manga, bookmarks, extraNextChapters)
				if (chapterIds.isEmpty()) {
					null
				} else {
					manga to DownloadTask(
						mangaId = manga.id,
						isPaused = false,
						isSilent = false,
						chaptersIds = chapterIds,
						destination = null,
						format = null,
						allowMeteredNetwork = allowMeteredNetwork,
					)
				}
			}
			if (tasks.isEmpty()) {
				onActionDone.call(ReversibleAction(R.string.no_bookmarked_chapters_to_download, null))
				return@launchJob
			}
			downloadScheduler.schedule(tasks)
			onDownloadStarted.call(Unit)
		}
	}

	fun getMigratableSeries(selectedIds: Set<Long>? = null): List<Pair<Manga, Int>> {
		val visibleMap = screenState.value.visibleByManga
		if (selectedIds != null && selectedIds.isNotEmpty()) {
			return visibleMap.mapNotNull { (manga, list) ->
				val count = list.count { it.pageId in selectedIds }
				if (count > 0) manga to count else null
			}
		}
		return visibleMap.map { (manga, list) -> manga to list.size }
	}
}

private class GroupSortEntry(
	val manga: Manga,
	val bookmarks: List<Bookmark>,
	val timeKey: Long,
	val chapterKey: Float,
)

internal fun buildBookmarksScreenState(
	rawMap: Map<Manga, List<Bookmark>>,
	rawQuery: String,
	order: BookmarkSortOrder,
	genreFilter: Set<String>,
	resources: Resources?,
	preferredLanguage: String?,
): BookmarksScreenState {
	if (rawMap.isEmpty()) {
		return BookmarksScreenState(
			items = listOf(
				EmptyState(
					icon = R.drawable.ic_empty_favourites,
					textPrimary = R.string.no_bookmarks_yet,
					textSecondary = R.string.no_bookmarks_summary,
					actionStringRes = 0,
				),
			),
			visibleByManga = emptyMap(),
			hasAnyBookmarks = false,
			genreState = BookmarksGenreBarState(),
		)
	}
	val preliminaryGenres = BookmarkGenreCatalog.collectGenres(
		mangas = rawMap.keys,
		selectedKeys = genreFilter,
		resources = resources,
		preferredLanguage = preferredLanguage,
	)
	val availableGenreKeys = preliminaryGenres.mapTo(HashSet(preliminaryGenres.size)) { it.key }
	val activeGenreFilter = if (genreFilter.isEmpty()) {
		emptySet()
	} else {
		genreFilter.intersect(availableGenreKeys)
	}
	val genres = if (activeGenreFilter.size == genreFilter.size) {
		preliminaryGenres
	} else {
		preliminaryGenres.map { it.copy(isSelected = it.key in activeGenreFilter) }
	}
	val genreState = BookmarksGenreBarState(
		genres = genres,
		selectedKeys = activeGenreFilter,
	)

	val normalizedQuery = rawQuery.trim()
	val filteredGroups = ArrayList<GroupSortEntry>(rawMap.size)
	for ((manga, bookmarks) in rawMap) {
		if (!BookmarkGenreCatalog.matchesGenres(manga, activeGenreFilter)) {
			continue
		}
		val chapters = manga.chapters.orEmpty()
		val mangaMatches = normalizedQuery.isEmpty() || manga.matchesBookmarkQuery(normalizedQuery)
		val needChapterOrder = order == BookmarkSortOrder.CHAPTER_ASC || !mangaMatches
		val chapterOrderMap = if (needChapterOrder && chapters.isNotEmpty()) {
			HashMap<Long, Int>(chapters.size).apply {
				chapters.forEachIndexed { index, ch -> put(ch.id, index) }
			}
		} else {
			emptyMap()
		}
		val matched = if (mangaMatches) {
			bookmarks
		} else {
			val chaptersById = chapters.associateBy(MangaChapter::id)
			bookmarks.filter { b ->
				val ch = chaptersById[b.chapterId] ?: BookmarkMatcher.reconstructChapter(b)
				if (ch != null) {
					val idx = chapterOrderMap[ch.id] ?: b.chapterIndex
					ch.matchesBookmarkQuery(
						normalizedQuery = normalizedQuery,
						localizedTitle = resources?.let { ch.getLocalizedTitle(it, idx) },
					)
				} else {
					b.chapterTitle?.contains(normalizedQuery, ignoreCase = true) == true ||
						(b.chapterNumber >= 0f && b.chapterNumber.toString().contains(normalizedQuery, ignoreCase = true)) ||
						b.chapterBranch?.contains(normalizedQuery, ignoreCase = true) == true
				}
			}
		}
		if (matched.isNotEmpty()) {
			val sortedBookmarks = matched.sortedByOrder(order, chapterOrderMap)
			val timeKey = when (order) {
				BookmarkSortOrder.CREATED_DESC,
				BookmarkSortOrder.CREATED_ASC -> sortedBookmarks.first().createdAt.toEpochMilli()

				BookmarkSortOrder.CHAPTER_ASC -> 0L
			}
			val chapterKey = if (order == BookmarkSortOrder.CHAPTER_ASC) {
				var minKey = Float.MAX_VALUE
				for (b in sortedBookmarks) {
					val idx = chapterOrderMap[b.chapterId]
					val ch = if (idx != null) chapters.getOrNull(idx) else null
					val key = when {
						ch != null && ch.number >= 0f -> ch.number
						idx != null -> idx.toFloat()
						b.chapterNumber >= 0f -> b.chapterNumber
						b.chapterIndex >= 0 -> b.chapterIndex.toFloat()
						else -> BookmarkMatcher.extractChapterNumberFromImageUrl(b.imageUrl) ?: continue
					}
					if (key < minKey) {
						minKey = key
					}
				}
				minKey
			} else {
				0f
			}
			filteredGroups.add(
				GroupSortEntry(
					manga = manga,
					bookmarks = sortedBookmarks,
					timeKey = timeKey,
					chapterKey = chapterKey,
				),
			)
		}
	}
	if (filteredGroups.isEmpty()) {
		val hasActiveFilter = normalizedQuery.isNotEmpty() || activeGenreFilter.isNotEmpty()
		return BookmarksScreenState(
			items = listOf(
				EmptyState(
					icon = R.drawable.ic_empty_favourites,
					textPrimary = R.string.no_bookmarks_matching_query,
					textSecondary = R.string.no_bookmarks_matching_summary,
					actionStringRes = if (hasActiveFilter) R.string.reset_filter else 0,
				),
			),
			visibleByManga = emptyMap(),
			hasAnyBookmarks = true,
			genreState = genreState,
		)
	}
	val titleComparator = Collator.getInstance().apply {
		strength = Collator.PRIMARY
	}
	when (order) {
		BookmarkSortOrder.CREATED_DESC -> filteredGroups.sortWith { a, b ->
			val cmp = b.timeKey.compareTo(a.timeKey)
			if (cmp != 0) cmp else titleComparator.compare(a.manga.title, b.manga.title)
		}

		BookmarkSortOrder.CREATED_ASC -> filteredGroups.sortWith { a, b ->
			val cmp = a.timeKey.compareTo(b.timeKey)
			if (cmp != 0) cmp else titleComparator.compare(a.manga.title, b.manga.title)
		}

		BookmarkSortOrder.CHAPTER_ASC -> filteredGroups.sortWith { a, b ->
			val cmp = a.chapterKey.compareTo(b.chapterKey)
			if (cmp != 0) cmp else titleComparator.compare(a.manga.title, b.manga.title)
		}
	}
	val visibleMap = LinkedHashMap<Manga, List<Bookmark>>(filteredGroups.size)
	val items = ArrayList<ListModel>(filteredGroups.sumOf { it.bookmarks.size + 1 })
	for (entry in filteredGroups) {
		visibleMap[entry.manga] = entry.bookmarks
		items.add(ListHeader(entry.manga.title, R.string.more, entry.manga))
		items.addAll(entry.bookmarks)
	}
	return BookmarksScreenState(
		items = items,
		visibleByManga = visibleMap,
		hasAnyBookmarks = true,
		genreState = genreState,
	)
}
