package org.koitharu.kotatsu.bookmarks.ui.genres

import android.os.Bundle
import android.text.Editable
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.viewModels
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.bookmarks.domain.BookmarkGenreCatalog
import org.koitharu.kotatsu.bookmarks.ui.AllBookmarksViewModel
import org.koitharu.kotatsu.core.ui.list.OnListItemClickListener
import org.koitharu.kotatsu.core.ui.sheet.AdaptiveSheetBehavior
import org.koitharu.kotatsu.core.ui.sheet.AdaptiveSheetCallback
import org.koitharu.kotatsu.core.ui.sheet.BaseAdaptiveSheet
import org.koitharu.kotatsu.core.ui.util.DefaultTextWatcher
import org.koitharu.kotatsu.core.util.ext.consumeAll
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.databinding.SheetTagsBinding
import org.koitharu.kotatsu.list.ui.model.EmptyState
import org.koitharu.kotatsu.list.ui.model.ListModel
import java.text.Collator

@AndroidEntryPoint
class BookmarkGenresSheet :
	BaseAdaptiveSheet<SheetTagsBinding>(),
	OnListItemClickListener<BookmarkGenreListItem>,
	DefaultTextWatcher,
	AdaptiveSheetCallback,
	View.OnFocusChangeListener,
	TextView.OnEditorActionListener {

	private val viewModel by viewModels<AllBookmarksViewModel>({ requireParentFragment() })
	private val searchQuery = MutableStateFlow("")

	override fun onCreateViewBinding(inflater: LayoutInflater, container: ViewGroup?): SheetTagsBinding {
		return SheetTagsBinding.inflate(inflater, container, false)
	}

	override fun onViewBindingCreated(binding: SheetTagsBinding, savedInstanceState: Bundle?) {
		super.onViewBindingCreated(binding, savedInstanceState)
		binding.headerBar.setTitle(R.string.bookmarks_genres_title)
		val adapter = BookmarkGenresAdapter(this)
		binding.recyclerView.adapter = adapter
		binding.recyclerView.setHasFixedSize(true)
		binding.editSearch.setText(searchQuery.value)
		binding.editSearch.addTextChangedListener(this)
		binding.editSearch.onFocusChangeListener = this
		binding.editSearch.setOnEditorActionListener(this)

		combine(viewModel.genreState, searchQuery) { state, query ->
			buildItems(state.genres, query)
		}.observe(viewLifecycleOwner, adapter)

		addSheetCallback(this, viewLifecycleOwner)
		disableFitToContents()
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val typeMask = WindowInsetsCompat.Type.systemBars()
		val barsInsets = insets.getInsets(typeMask)
		viewBinding?.recyclerView?.setPadding(
			barsInsets.left,
			barsInsets.top,
			barsInsets.right,
			barsInsets.bottom,
		)
		return insets.consumeAll(typeMask)
	}

	override fun onItemClick(item: BookmarkGenreListItem, view: View) {
		viewModel.toggleGenre(item.option.key)
	}

	override fun onFocusChange(v: View?, hasFocus: Boolean) {
		setExpanded(
			isExpanded = hasFocus || isExpanded,
			isLocked = hasFocus,
		)
	}

	override fun onEditorAction(v: TextView, actionId: Int, event: KeyEvent?): Boolean {
		return if (actionId == EditorInfo.IME_ACTION_SEARCH) {
			v.clearFocus()
			true
		} else {
			false
		}
	}

	override fun afterTextChanged(s: Editable?) {
		searchQuery.value = s?.toString().orEmpty()
	}

	override fun onStateChanged(sheet: View, newState: Int) {
		viewBinding?.recyclerView?.isFastScrollerEnabled = newState == AdaptiveSheetBehavior.STATE_EXPANDED
	}

	private fun buildItems(
		genres: List<org.koitharu.kotatsu.bookmarks.domain.BookmarkGenreOption>,
		rawQuery: String,
	): List<ListModel> {
		val normalizedQuery = BookmarkGenreCatalog.normalizeLookupKey(rawQuery)
		val compactQuery = normalizedQuery.replace(" ", "")
		val rawTrimmed = rawQuery.trim()
		val filtered = if (normalizedQuery.isEmpty() && rawTrimmed.isEmpty()) {
			genres
		} else {
			genres.filter { option ->
				option.searchAliases.any { alias ->
					val normalizedAlias = BookmarkGenreCatalog.normalizeLookupKey(alias)
					(rawTrimmed.isNotEmpty() && alias.contains(rawTrimmed, ignoreCase = true)) ||
						(normalizedQuery.isNotEmpty() && normalizedQuery in normalizedAlias) ||
						(compactQuery.isNotEmpty() && compactQuery in normalizedAlias.replace(" ", ""))
				}
			}
		}
		if (filtered.isEmpty()) {
			return listOf(
				EmptyState(
					icon = R.drawable.ic_empty_common,
					textPrimary = R.string.bookmarks_no_genres_matching,
					textSecondary = 0,
					actionStringRes = 0,
				),
			)
		}
		val collator = Collator.getInstance().apply {
			strength = Collator.PRIMARY
		}
		return filtered
			.sortedWith { a, b -> collator.compare(a.title, b.title) }
			.map(::BookmarkGenreListItem)
	}

	companion object {
		private const val TAG = "BookmarkGenresSheet"

		fun show(fm: FragmentManager) {
			if (fm.findFragmentByTag(TAG) == null) {
				BookmarkGenresSheet().show(fm, TAG)
			}
		}
	}
}
