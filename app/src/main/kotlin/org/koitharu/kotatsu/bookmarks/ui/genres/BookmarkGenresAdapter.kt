package org.koitharu.kotatsu.bookmarks.ui.genres

import android.content.Context
import android.graphics.Color
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import androidx.core.text.buildSpannedString
import androidx.core.text.inSpans
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import org.koitharu.kotatsu.bookmarks.domain.BookmarkGenreOption
import org.koitharu.kotatsu.core.ui.BaseListAdapter
import org.koitharu.kotatsu.core.ui.list.OnListItemClickListener
import org.koitharu.kotatsu.core.ui.list.fastscroll.FastScroller
import org.koitharu.kotatsu.core.util.ext.getThemeColor
import org.koitharu.kotatsu.core.util.ext.setChecked
import org.koitharu.kotatsu.databinding.ItemCheckableNewBinding
import org.koitharu.kotatsu.list.ui.ListModelDiffCallback
import org.koitharu.kotatsu.list.ui.adapter.ListItemType
import org.koitharu.kotatsu.list.ui.adapter.emptyStateListAD
import org.koitharu.kotatsu.list.ui.model.ListModel

data class BookmarkGenreListItem(
	val option: BookmarkGenreOption,
) : ListModel {

	override fun areItemsTheSame(other: ListModel): Boolean {
		return other is BookmarkGenreListItem && other.option.key == option.key
	}

	override fun getChangePayload(previousState: ListModel): Any? {
		return if (previousState is BookmarkGenreListItem && previousState.option.isSelected != option.isSelected) {
			ListModelDiffCallback.PAYLOAD_CHECKED_CHANGED
		} else {
			super.getChangePayload(previousState)
		}
	}
}

class BookmarkGenresAdapter(
	listener: OnListItemClickListener<BookmarkGenreListItem>,
) : BaseListAdapter<ListModel>(), FastScroller.SectionIndexer {

	init {
		addDelegate(ListItemType.FILTER_TAG, genreItemDelegate(listener))
		addDelegate(ListItemType.STATE_EMPTY, emptyStateListAD(null))
	}

	override fun getSectionText(context: Context, position: Int): CharSequence? {
		return (items.getOrNull(position) as? BookmarkGenreListItem)?.option?.title?.firstOrNull()?.uppercase()
	}

	private fun genreItemDelegate(
		listener: OnListItemClickListener<BookmarkGenreListItem>,
	) = adapterDelegateViewBinding<BookmarkGenreListItem, ListModel, ItemCheckableNewBinding>(
		{ layoutInflater, parent -> ItemCheckableNewBinding.inflate(layoutInflater, parent, false) },
	) {
		itemView.setOnClickListener {
			listener.onItemClick(item, itemView)
		}

		bind { payloads ->
			val option = item.option
			binding.root.text = buildSpannedString {
				append(option.title)
				if (option.seriesCount > 0) {
					append("  ")
					inSpans(
						ForegroundColorSpan(
							context.getThemeColor(
								android.R.attr.textColorSecondary,
								Color.LTGRAY,
							),
						),
						RelativeSizeSpan(0.8f),
					) {
						append(option.seriesCount.toString())
					}
				}
			}
			binding.root.setChecked(option.isSelected, ListModelDiffCallback.PAYLOAD_CHECKED_CHANGED in payloads)
		}
	}
}
