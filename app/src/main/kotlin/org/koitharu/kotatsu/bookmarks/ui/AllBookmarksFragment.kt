package org.koitharu.kotatsu.bookmarks.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.view.ActionMode
import androidx.appcompat.widget.SearchView
import androidx.core.graphics.Insets
import androidx.core.view.MenuProvider
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import dagger.hilt.android.AndroidEntryPoint
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.bookmarks.domain.Bookmark
import org.koitharu.kotatsu.bookmarks.domain.BookmarkGenreOption
import org.koitharu.kotatsu.bookmarks.domain.BookmarkSortOrder
import org.koitharu.kotatsu.bookmarks.ui.adapter.BookmarksAdapter
import org.koitharu.kotatsu.bookmarks.ui.genres.BookmarkGenresSheet
import org.koitharu.kotatsu.bookmarks.ui.migrate.BookmarkMigrationSheet
import org.koitharu.kotatsu.core.exceptions.resolve.SnackbarErrorObserver
import org.koitharu.kotatsu.core.model.getTitle
import org.koitharu.kotatsu.core.nav.ReaderIntent
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.ui.BaseFragment
import org.koitharu.kotatsu.core.ui.dialog.buildAlertDialog
import org.koitharu.kotatsu.core.ui.list.ListSelectionController
import org.koitharu.kotatsu.core.ui.list.OnListItemClickListener
import org.koitharu.kotatsu.core.ui.list.fastscroll.FastScroller
import org.koitharu.kotatsu.core.ui.util.MenuInvalidator
import org.koitharu.kotatsu.core.ui.util.RecyclerViewOwner
import org.koitharu.kotatsu.core.ui.util.ReversibleActionObserver
import org.koitharu.kotatsu.core.ui.widgets.ChipsView
import org.koitharu.kotatsu.core.util.ext.addMenuProvider
import org.koitharu.kotatsu.core.util.ext.consumeAllSystemBarsInsets
import org.koitharu.kotatsu.core.util.ext.findAppCompatDelegate
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.core.util.ext.observeEvent
import org.koitharu.kotatsu.core.util.ext.systemBarsInsets
import org.koitharu.kotatsu.databinding.FragmentBookmarksBinding
import org.koitharu.kotatsu.download.ui.worker.DownloadStartedObserver
import org.koitharu.kotatsu.list.ui.GridSpanResolver
import org.koitharu.kotatsu.list.ui.adapter.ListHeaderClickListener
import org.koitharu.kotatsu.list.ui.adapter.ListItemType
import org.koitharu.kotatsu.list.ui.adapter.ListStateHolderListener
import org.koitharu.kotatsu.list.ui.adapter.TypedListSpacingDecoration
import org.koitharu.kotatsu.list.ui.model.ListHeader
import org.koitharu.kotatsu.list.ui.model.LoadingState
import org.koitharu.kotatsu.main.ui.owners.AppBarOwner
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.reader.ui.PageSaveHelper
import javax.inject.Inject

private const val MAX_INLINE_GENRE_CHIPS = 30
private const val ALL_GENRES_CHIP_THRESHOLD = 5

@AndroidEntryPoint
class AllBookmarksFragment :
	BaseFragment<FragmentBookmarksBinding>(),
	RecyclerViewOwner,
	ListStateHolderListener,
	OnListItemClickListener<Bookmark>,
	ListSelectionController.Callback,
	FastScroller.FastScrollListener,
	ListHeaderClickListener,
	ChipsView.OnChipClickListener {

	@Inject
	lateinit var settings: AppSettings

	@Inject
	lateinit var pageSaveHelperFactory: PageSaveHelper.Factory

	private lateinit var pageSaveHelper: PageSaveHelper
	private val viewModel by viewModels<AllBookmarksViewModel>()
	private var bookmarksAdapter: BookmarksAdapter? = null
	private var selectionController: ListSelectionController? = null
	private var searchMenuItem: MenuItem? = null
	private var lastSortOrder: BookmarkSortOrder? = null
	private var lastQuery: String? = null
	private var lastGenres: Set<String>? = null
	private var lastSystemBars: Insets? = null
	private var lastRandomBookmarkPageId: Long? = null

	override val recyclerView: RecyclerView?
		get() = viewBinding?.recyclerView

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		pageSaveHelper = pageSaveHelperFactory.create(this)
	}

	override fun onCreateViewBinding(
		inflater: LayoutInflater,
		container: ViewGroup?,
	): FragmentBookmarksBinding {
		return FragmentBookmarksBinding.inflate(inflater, container, false)
	}

	override fun onViewBindingCreated(
		binding: FragmentBookmarksBinding,
		savedInstanceState: Bundle?,
	) {
		super.onViewBindingCreated(binding, savedInstanceState)
		selectionController = ListSelectionController(
			appCompatDelegate = checkNotNull(findAppCompatDelegate()),
			decoration = BookmarksSelectionDecoration(binding.root.context),
			registryOwner = this,
			callback = this,
		)
		bookmarksAdapter = BookmarksAdapter(
			clickListener = this,
			headerClickListener = this,
			stateHolderListener = this,
		)
		val spanSizeLookup = SpanSizeLookup()
		with(binding.recyclerView) {
			setHasFixedSize(true)
			val spanResolver = GridSpanResolver(resources)
			addItemDecoration(TypedListSpacingDecoration(context, false))
			adapter = bookmarksAdapter
			addOnLayoutChangeListener(spanResolver)
			spanResolver.setGridSize(settings.gridSize / 100f, this)
			val lm = GridLayoutManager(context, spanResolver.spanCount)
			lm.spanSizeLookup = spanSizeLookup
			layoutManager = lm
			selectionController?.attachToRecyclerView(this)
		}
		binding.chipsGenres.onChipClickListener = this
		viewModel.genreState.observe(viewLifecycleOwner, ::renderGenreChips)
		viewModel.content.observe(viewLifecycleOwner) { items ->
			if (items.singleOrNull() is LoadingState) {
				bookmarksAdapter?.setItems(items, spanSizeLookup)
				return@observe
			}
			val currentOrder = viewModel.sortOrder.value
			val currentQuery = viewModel.query.value
			val currentGenres = viewModel.genreState.value.selectedKeys
			val sortChanged = lastSortOrder != null && lastSortOrder != currentOrder
			val queryChanged = lastQuery != null && lastQuery != currentQuery
			val genresChanged = lastGenres != null && lastGenres != currentGenres
			lastSortOrder = currentOrder
			lastQuery = currentQuery
			lastGenres = currentGenres
			if (sortChanged || queryChanged || genresChanged) {
				val rv = viewBinding?.recyclerView
				rv?.stopScroll()
				bookmarksAdapter?.setItems(items) {
					spanSizeLookup.run()
					val currentRv = viewBinding?.recyclerView ?: return@setItems
					currentRv.stopScroll()
					(currentRv.layoutManager as? GridLayoutManager)?.scrollToPositionWithOffset(0, 0)
					if (sortChanged || (currentQuery.isEmpty() && currentGenres.isEmpty())) {
						(activity as? AppBarOwner)?.appBar?.setExpanded(true, true)
					}
					currentRv.post {
						val postedRv = viewBinding?.recyclerView ?: return@post
						postedRv.stopScroll()
						(postedRv.layoutManager as? GridLayoutManager)?.scrollToPositionWithOffset(0, 0)
					}
				}
			} else {
				bookmarksAdapter?.setItems(items, spanSizeLookup)
			}
		}
		viewModel.onError.observeEvent(
			viewLifecycleOwner,
			SnackbarErrorObserver(binding.recyclerView, this),
		)
		viewModel.onActionDone.observeEvent(viewLifecycleOwner, ReversibleActionObserver(binding.recyclerView))
		viewModel.onDownloadStarted.observeEvent(viewLifecycleOwner, DownloadStartedObserver(binding.recyclerView))
		addMenuProvider(BookmarksMenuProvider())
		val menuInvalidator = MenuInvalidator(requireActivity())
		viewModel.hasBookmarks.observe(viewLifecycleOwner, menuInvalidator)
		viewModel.hasVisibleBookmarks.observe(viewLifecycleOwner, menuInvalidator)
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val barsInsets = insets.systemBarsInsets
		lastSystemBars = barsInsets
		viewBinding?.let { applyContentPadding(it, barsInsets) }
		return insets.consumeAllSystemBarsInsets()
	}

	override fun onDestroyView() {
		super.onDestroyView()
		bookmarksAdapter = null
		selectionController = null
		searchMenuItem = null
		lastSortOrder = null
		lastQuery = null
		lastGenres = null
		lastSystemBars = null
	}

	override fun onItemClick(item: Bookmark, view: View) {
		if (selectionController?.onItemClick(item.pageId) != true) {
			openBookmark(item)
		}
	}

	override fun onChipClick(chip: Chip, data: Any?) {
		when (data) {
			GenreChipAction.ClearAll -> viewModel.clearGenreFilter()
			GenreChipAction.OpenAllGenres -> BookmarkGenresSheet.show(childFragmentManager)
			is String -> viewModel.toggleGenre(data)
		}
	}

	private fun openBookmark(item: Bookmark) {
		val ctx = context ?: return
		val intent = ReaderIntent.Builder(ctx)
			.bookmark(item)
			.incognito()
			.build()
		router.openReader(intent)
		Toast.makeText(ctx, R.string.incognito_mode, Toast.LENGTH_SHORT).show()
	}

	private fun openRandomBookmark() {
		val picked = viewModel.pickRandomBookmark(lastRandomBookmarkPageId) ?: return
		lastRandomBookmarkPageId = picked.pageId
		openBookmark(picked)
	}

	override fun onListHeaderClick(item: ListHeader, view: View) {
		val manga = item.payload as? Manga ?: return
		router.openDetails(manga)
	}

	override fun onItemLongClick(item: Bookmark, view: View): Boolean {
		return selectionController?.onItemLongClick(view, item.pageId) == true
	}

	override fun onItemContextClick(item: Bookmark, view: View): Boolean {
		return selectionController?.onItemContextClick(view, item.pageId) == true
	}

	override fun onRetryClick(error: Throwable) = Unit

	override fun onEmptyActionClick() {
		viewModel.clearFilters()
		val item = searchMenuItem
		if (item != null && item.isActionViewExpanded) {
			item.collapseActionView()
		}
	}

	override fun onFastScrollStart(fastScroller: FastScroller) {
		(activity as? AppBarOwner)?.appBar?.setExpanded(false, true)
	}

	override fun onFastScrollStop(fastScroller: FastScroller) = Unit

	override fun onSelectionChanged(controller: ListSelectionController, count: Int) {
		requireViewBinding().recyclerView.invalidateItemDecorations()
	}

	override fun onCreateActionMode(
		controller: ListSelectionController,
		menuInflater: MenuInflater,
		menu: Menu,
	): Boolean {
		menuInflater.inflate(R.menu.mode_bookmarks, menu)
		if (menu.findItem(R.id.action_download_bookmarked) == null) {
			menu.addSubMenu(
				Menu.NONE,
				R.id.action_download_bookmarked,
				Menu.NONE,
				R.string.download_bookmarked_chapters,
			).apply {
				setIcon(R.drawable.ic_download)
				item.setIcon(R.drawable.ic_download)
				item.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
				add(Menu.NONE, R.id.action_download_bookmarked_only, Menu.NONE, R.string.download_bookmarked_only)
				add(Menu.NONE, R.id.action_download_bookmarked_next_2, Menu.NONE, R.string.download_bookmarked_next_2)
				add(Menu.NONE, R.id.action_download_bookmarked_next_3, Menu.NONE, R.string.download_bookmarked_next_3)
			}
		}
		if (menu.findItem(R.id.action_migrate_bookmarks) == null) {
			menu.add(
				Menu.NONE,
				R.id.action_migrate_bookmarks,
				Menu.NONE,
				R.string.migrate_bookmarks,
			).setIcon(R.drawable.ic_replace)
				.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
		}
		return true
	}

	override fun onActionItemClicked(
		controller: ListSelectionController,
		mode: ActionMode?,
		item: MenuItem,
	): Boolean {
		return when (item.itemId) {
			R.id.action_remove -> {
				val ids = selectionController?.snapshot() ?: return false
				viewModel.removeBookmarks(ids)
				mode?.finish()
				true
			}

			R.id.action_save -> {
				viewModel.savePages(pageSaveHelper, selectionController?.snapshot() ?: return false)
				mode?.finish()
				true
			}

			R.id.action_download_bookmarked_only -> {
				val ids = selectionController?.snapshot() ?: return false
				downloadBookmarkedChapters(ids, extraNextChapters = 0)
				mode?.finish()
				true
			}

			R.id.action_download_bookmarked_next_2 -> {
				val ids = selectionController?.snapshot() ?: return false
				downloadBookmarkedChapters(ids, extraNextChapters = 2)
				mode?.finish()
				true
			}

			R.id.action_download_bookmarked_next_3 -> {
				val ids = selectionController?.snapshot() ?: return false
				downloadBookmarkedChapters(ids, extraNextChapters = 3)
				mode?.finish()
				true
			}

			R.id.action_migrate_bookmarks -> {
				val ids = selectionController?.snapshot() ?: return false
				openMigrationPicker(ids)
				mode?.finish()
				true
			}

			else -> false
		}
	}

	private fun renderGenreChips(state: BookmarksGenreBarState) {
		val binding = viewBinding ?: return
		val wasVisible = binding.scrollChips.isVisible
		if (state.genres.isEmpty()) {
			binding.scrollChips.isVisible = false
			binding.chipsGenres.setChips(emptyList())
			if (wasVisible) {
				lastSystemBars?.let { applyContentPadding(binding, it) }
			}
			return
		}
		val activeCount = state.selectedKeys.size
		val inlineGenres = selectInlineGenres(state.genres)
		val chips = buildList(inlineGenres.size + 2) {
			if (state.genres.size > 1) {
				add(
					ChipsView.ChipModel(
						titleResId = R.string.bookmarks_filter_all_genres,
						isChecked = activeCount == 0,
						data = GenreChipAction.ClearAll,
					),
				)
			}
			if (state.genres.size > ALL_GENRES_CHIP_THRESHOLD) {
				add(
					ChipsView.ChipModel(
						titleResId = R.string.bookmarks_filter_more_genres,
						icon = R.drawable.ic_filter_menu,
						counter = activeCount,
						isChecked = activeCount > 0,
						isDropdown = true,
						data = GenreChipAction.OpenAllGenres,
					),
				)
			}
			for (genre in inlineGenres) {
				add(
					ChipsView.ChipModel(
						title = genre.title,
						counter = genre.seriesCount,
						isChecked = genre.isSelected,
						data = genre.key,
					),
				)
			}
		}
		binding.chipsGenres.setChips(chips)
		binding.scrollChips.isVisible = true
		if (!wasVisible) {
			lastSystemBars?.let { applyContentPadding(binding, it) }
		}
	}

	private fun selectInlineGenres(genres: List<BookmarkGenreOption>): List<BookmarkGenreOption> {
		if (genres.size <= MAX_INLINE_GENRE_CHIPS) {
			return genres
		}
		val selected = genres.filter { it.isSelected }
		val unselected = genres.filterNot { it.isSelected }
		return (selected + unselected).take(MAX_INLINE_GENRE_CHIPS)
	}

	private fun applyContentPadding(binding: FragmentBookmarksBinding, barsInsets: Insets) {
		val basePadding = resources.getDimensionPixelOffset(R.dimen.list_spacing_normal)
		val chipPadding = resources.getDimensionPixelOffset(R.dimen.list_spacing)
		if (binding.scrollChips.isVisible) {
			binding.scrollChips.updatePadding(
				left = barsInsets.left + chipPadding,
				top = barsInsets.top,
				right = barsInsets.right + chipPadding,
			)
			binding.recyclerView.setPadding(
				barsInsets.left + basePadding,
				basePadding,
				barsInsets.right + basePadding,
				barsInsets.bottom + basePadding,
			)
		} else {
			binding.recyclerView.setPadding(
				barsInsets.left + basePadding,
				barsInsets.top + basePadding,
				barsInsets.right + basePadding,
				barsInsets.bottom + basePadding,
			)
		}
	}

	private fun downloadBookmarkedChapters(selectedIds: Set<Long>?, extraNextChapters: Int = 0) {
		router.askForDownloadOverMeteredNetwork { allow ->
			viewModel.downloadBookmarkedChapters(selectedIds, allow, extraNextChapters)
		}
	}

	private fun openMigrationPicker(selectedIds: Set<Long>?) {
		val candidates = viewModel.getMigratableSeries(selectedIds)
		if (candidates.isEmpty()) {
			return
		}
		if (candidates.size == 1) {
			BookmarkMigrationSheet.show(childFragmentManager, candidates.first().first)
			return
		}
		val context = context ?: return
		val labels = candidates.map { (manga, count) ->
			"${manga.title} (${manga.source.getTitle(context)} · ${getString(R.string.bookmarks_count_badge, count)})"
		}.toTypedArray()
		buildAlertDialog(context, isCentered = true) {
			setTitle(R.string.bookmark_migration_choose_series)
			setItems(labels) { _, which ->
				candidates.getOrNull(which)?.first?.let { target ->
					BookmarkMigrationSheet.show(childFragmentManager, target)
				}
			}
			setNegativeButton(android.R.string.cancel, null)
		}.show()
	}

	private enum class GenreChipAction {
		ClearAll,
		OpenAllGenres,
	}

	private inner class BookmarksMenuProvider :
		MenuProvider,
		SearchView.OnQueryTextListener,
		MenuItem.OnActionExpandListener {

		override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
			menuInflater.inflate(R.menu.opt_bookmarks, menu)
			val searchItem = menu.findItem(R.id.action_bookmarks_search)
			searchMenuItem = searchItem
			searchItem?.setOnActionExpandListener(this)
			val searchView = searchItem?.actionView as? SearchView
			if (searchView != null) {
				searchView.setOnQueryTextListener(this)
				searchView.setIconifiedByDefault(false)
				searchView.queryHint = getString(R.string.search_bookmarks_hint)
				val currentQuery = viewModel.query.value
				if (currentQuery.isNotEmpty() && !searchItem.isActionViewExpanded) {
					searchItem.expandActionView()
					searchView.setQuery(currentQuery, false)
				}
			}
		}

		override fun onPrepareMenu(menu: Menu) {
			super.onPrepareMenu(menu)
			val hasAny = viewModel.hasBookmarks.value
			val hasVisible = viewModel.hasVisibleBookmarks.value
			menu.findItem(R.id.action_random)?.isVisible = hasVisible
			menu.findItem(R.id.action_bookmarks_search)?.isVisible = hasAny
			menu.findItem(R.id.action_bookmarks_sort)?.isVisible = hasAny
			menu.findItem(R.id.action_download_bookmarked)?.isVisible = hasAny
			menu.findItem(R.id.action_migrate_bookmarks)?.isVisible = hasAny
			val checkedSortId = when (viewModel.sortOrder.value) {
				BookmarkSortOrder.CREATED_DESC -> R.id.action_bookmarks_sort_newest
				BookmarkSortOrder.CREATED_ASC -> R.id.action_bookmarks_sort_oldest
				BookmarkSortOrder.CHAPTER_ASC -> R.id.action_bookmarks_sort_chapter
			}
			menu.findItem(checkedSortId)?.isChecked = true
		}

		override fun onMenuItemSelected(menuItem: MenuItem): Boolean = when (menuItem.itemId) {
			R.id.action_random -> {
				openRandomBookmark()
				true
			}

			R.id.action_bookmarks_sort_newest -> {
				menuItem.isChecked = true
				viewModel.setSortOrder(BookmarkSortOrder.CREATED_DESC)
				true
			}

			R.id.action_bookmarks_sort_oldest -> {
				menuItem.isChecked = true
				viewModel.setSortOrder(BookmarkSortOrder.CREATED_ASC)
				true
			}

			R.id.action_bookmarks_sort_chapter -> {
				menuItem.isChecked = true
				viewModel.setSortOrder(BookmarkSortOrder.CHAPTER_ASC)
				true
			}

			R.id.action_download_bookmarked_only -> {
				downloadBookmarkedChapters(selectedIds = null, extraNextChapters = 0)
				true
			}

			R.id.action_download_bookmarked_next_2 -> {
				downloadBookmarkedChapters(selectedIds = null, extraNextChapters = 2)
				true
			}

			R.id.action_download_bookmarked_next_3 -> {
				downloadBookmarkedChapters(selectedIds = null, extraNextChapters = 3)
				true
			}

			R.id.action_migrate_bookmarks -> {
				openMigrationPicker(selectedIds = null)
				true
			}

			else -> false
		}

		override fun onMenuItemActionExpand(item: MenuItem): Boolean {
			(activity as? AppBarOwner)?.appBar?.setExpanded(false, true)
			return true
		}

		override fun onMenuItemActionCollapse(item: MenuItem): Boolean {
			(item.actionView as? SearchView)?.setQuery("", false)
			viewModel.setQuery(null)
			return true
		}

		override fun onQueryTextSubmit(query: String?): Boolean {
			viewModel.setQuery(query)
			return true
		}

		override fun onQueryTextChange(newText: String?): Boolean {
			viewModel.setQuery(newText)
			return true
		}
	}

	private inner class SpanSizeLookup : GridLayoutManager.SpanSizeLookup(), Runnable {

		init {
			isSpanIndexCacheEnabled = true
			isSpanGroupIndexCacheEnabled = true
		}

		override fun getSpanSize(position: Int): Int {
			val total = (viewBinding?.recyclerView?.layoutManager as? GridLayoutManager)?.spanCount
				?: return 1
			return when (bookmarksAdapter?.getItemViewType(position)) {
				ListItemType.PAGE_THUMB.ordinal -> 1
				else -> total
			}
		}

		override fun run() {
			invalidateSpanGroupIndexCache()
			invalidateSpanIndexCache()
		}
	}
}
