package org.koitharu.kotatsu.comments

import android.text.format.DateUtils
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.parcelable.ParcelableChapter
import org.koitharu.kotatsu.core.model.parcelable.ParcelableManga
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.ui.BaseViewModel
import org.koitharu.kotatsu.core.util.ext.MutableEventFlow
import org.koitharu.kotatsu.core.util.ext.call
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug
import org.koitharu.kotatsu.details.data.CommunityRepository
import org.koitharu.kotatsu.parsers.exception.AuthRequiredException
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.community.SourceComment
import org.koitharu.kotatsu.parsers.model.community.SourceCommentSort
import org.koitharu.kotatsu.parsers.model.community.SourceCommunityCapabilities
import org.koitharu.kotatsu.parsers.model.community.SourceMangaCommunityInfo
import org.koitharu.kotatsu.parsers.util.runCatchingCancellable
import org.koitharu.kotatsu.reader.domain.translate.api.MangaTranslationService
import org.koitharu.kotatsu.reader.domain.translate.api.TranslationLanguages
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class SourceCommentsViewModel @Inject constructor(
	savedStateHandle: SavedStateHandle,
	private val communityRepository: CommunityRepository,
	private val appSettings: AppSettings,
	private val translationService: MangaTranslationService,
) : BaseViewModel() {

	val manga: Manga = requireNotNull(savedStateHandle.get<ParcelableManga>(ARG_MANGA)).manga
	val chapter: MangaChapter? = savedStateHandle.get<ParcelableChapter>(ARG_CHAPTER)?.chapter
	val capabilities: SourceCommunityCapabilities =
		communityRepository.capabilities(manga.source) ?: SourceCommunityCapabilities()

	val effectiveChapter: MangaChapter? = chapter?.takeIf { capabilities.supportsChapterComments }

	val hasNativeTab: Boolean = capabilities.supportsNativeComments
	val hasWidgetTab: Boolean = capabilities.supportsWidgetFallback
	val showTabSwitcher: Boolean = hasNativeTab && hasWidgetTab
	val defaultTab: CommentsTab = if (hasNativeTab) CommentsTab.NATIVE else CommentsTab.WIDGET

	private val _selectedTab = MutableStateFlow(defaultTab)
	val selectedTab: StateFlow<CommentsTab> = _selectedTab.asStateFlow()

	private val initialSort: SourceCommentSort = when {
		SourceCommentSort.NEWEST in capabilities.supportedSorts -> SourceCommentSort.NEWEST
		else -> capabilities.supportedSorts.firstOrNull() ?: SourceCommentSort.NEWEST
	}

	private val _nativeState = MutableStateFlow(NativeCommentsUiState(sort = initialSort))
	val nativeState: StateFlow<NativeCommentsUiState> = _nativeState.asStateFlow()

	private val _widgetState = MutableStateFlow(WidgetCommentsUiState())
	val widgetState: StateFlow<WidgetCommentsUiState> = _widgetState.asStateFlow()

	val onAuthRequired = MutableEventFlow<MangaSource>()
	val onCommentPosted = MutableEventFlow<Unit>()
	val onPrefillComposer = MutableEventFlow<String>()
	val onMessage = MutableEventFlow<Int>()
	val onCommunityChanged = MutableEventFlow<Unit>()

	private val repliesMap = HashMap<String, ReplyThreadState>()
	private val revealedSpoilerIds = HashSet<String>()
	private val likingCommentIds = HashSet<String>()
	private val translationLock = Any()
	private val translatedCommentBodies = HashMap<String, String>()
	private val showingTranslatedCommentIds = HashSet<String>()
	private val translatingCommentIds = HashSet<String>()
	private var translationEpoch: Int = 0

	private var loadCommentsJob: Job? = null
	private var loadWidgetJob: Job? = null
	private var nativeLoadedOnce = false
	private var widgetLoadedOnce = false

	init {
		refreshInfo(force = false)
		if (defaultTab == CommentsTab.NATIVE) {
			loadComments(reset = true)
		} else if (hasWidgetTab) {
			loadWidgetContext(force = false)
		}
	}

	fun getUserAgent(): String? = communityRepository.getUserAgent(manga.source)

	fun selectTab(tab: CommentsTab) {
		if (_selectedTab.value == tab) {
			return
		}
		_selectedTab.value = tab
		when (tab) {
			CommentsTab.NATIVE -> if (!nativeLoadedOnce && hasNativeTab) {
				loadComments(reset = true)
			}

			CommentsTab.WIDGET -> if (!widgetLoadedOnce && hasWidgetTab) {
				loadWidgetContext(force = false)
			}
		}
	}

	fun selectSort(sort: SourceCommentSort) {
		if (_nativeState.value.sort == sort) {
			return
		}
		_nativeState.update { it.copy(sort = sort) }
		loadComments(reset = true)
	}

	fun refresh() {
		refreshInfo(force = true)
		when (_selectedTab.value) {
			CommentsTab.NATIVE -> if (hasNativeTab) {
				loadComments(reset = true, isRefresh = true)
			}

			CommentsTab.WIDGET -> if (hasWidgetTab) {
				loadWidgetContext(force = true)
			}
		}
	}

	fun onAuthCompleted() {
		launchJob(Dispatchers.Default) {
			communityRepository.invalidate(manga.source)
			refreshInfo(force = true)
			if (hasNativeTab) {
				loadComments(reset = true, isRefresh = true)
			}
			if (hasWidgetTab && _selectedTab.value == CommentsTab.WIDGET) {
				loadWidgetContext(force = true)
			}
		}
	}

	fun loadMoreComments() {
		val current = _nativeState.value
		if (current.isLoading || current.isLoadingMore || !current.hasNextPage) {
			return
		}
		loadCommentsJob = launchJob(Dispatchers.Default) {
			_nativeState.update { it.copy(isLoadingMore = true) }
			publishNativeItems()
			runCatchingCancellable {
				communityRepository.getComments(
					manga = manga,
					chapter = effectiveChapter,
					page = current.nextPage,
					sort = current.sort,
					cursor = current.nextCursor,
				)
			}.onSuccess { pageResult ->
				val merged = normalizeCommentTree(mergeComments(current.comments, pageResult.comments))
				cacheWidgetFromPageIfMissing(pageResult.widgetContext)
				_nativeState.update {
					it.copy(
						isLoadingMore = false,
						comments = merged,
						hasNextPage = pageResult.hasNextPage,
						nextPage = pageResult.page + 1,
						nextCursor = pageResult.nextCursor,
						totalCount = pageResult.totalCount ?: it.totalCount,
					)
				}
				publishNativeItems()
			}.onFailure { error ->
				error.printStackTraceDebug()
				_nativeState.update { it.copy(isLoadingMore = false) }
				publishNativeItems()
				handleActionError(error)
			}
		}
	}

	fun toggleSpoiler(commentId: String) {
		if (!revealedSpoilerIds.add(commentId)) {
			revealedSpoilerIds.remove(commentId)
		}
		publishNativeItems()
	}

	fun toggleTranslateComment(comment: SourceComment) {
		val commentId = comment.id
		val cachedHit: Boolean
		synchronized(translationLock) {
			if (commentId in translatingCommentIds) {
				return
			}
			if (translatedCommentBodies.containsKey(commentId)) {
				if (!showingTranslatedCommentIds.add(commentId)) {
					showingTranslatedCommentIds.remove(commentId)
				}
				cachedHit = true
			} else {
				val bodyText = extractPlainBody(comment)
				if (bodyText.isBlank()) {
					return
				}
				translatingCommentIds.add(commentId)
				cachedHit = false
			}
		}
		if (cachedHit) {
			publishNativeItems()
			return
		}

		publishNativeItems()
		val epochAtStart = synchronized(translationLock) { translationEpoch }
		val bodyText = extractPlainBody(comment)
		launchJob(Dispatchers.Default) {
			val targetLang = resolveActiveAppLanguageCode(appSettings)
			val settingsSnapshot = appSettings.getTranslationSettingsSnapshot()
			runCatchingCancellable {
				translationService.translateCommentText(
					text = bodyText,
					targetLang = targetLang,
					settings = settingsSnapshot,
				)
			}.onSuccess { translated ->
				synchronized(translationLock) {
					translatingCommentIds.remove(commentId)
					if (translationEpoch == epochAtStart && translated.isNotBlank()) {
						translatedCommentBodies[commentId] = translated
						showingTranslatedCommentIds.add(commentId)
					}
				}
				publishNativeItems()
			}.onFailure { error ->
				error.printStackTraceDebug()
				synchronized(translationLock) {
					translatingCommentIds.remove(commentId)
				}
				publishNativeItems()
				handleActionError(error)
			}
		}
	}

	private fun extractPlainBody(comment: SourceComment): String {
		return SourceCommentContentParser.parse(comment).text.toString().trim()
	}

	fun toggleReplies(comment: SourceComment) {
		val existing = repliesMap[comment.id]
		if (existing != null) {
			if (existing.isLoading) {
				return
			}
			if (existing.isExpanded) {
				repliesMap[comment.id] = existing.copy(isExpanded = false)
				publishNativeItems()
				return
			}
			if (existing.replies.isNotEmpty()) {
				repliesMap[comment.id] = existing.copy(isExpanded = true)
				publishNativeItems()
				return
			}
		}
		if (comment.replies.isNotEmpty() && comment.replies.size >= comment.repliesCount) {
			repliesMap[comment.id] = ReplyThreadState(
				replies = comment.replies,
				isExpanded = true,
				hasNextPage = false,
			)
			publishNativeItems()
			return
		}
		launchJob(Dispatchers.Default) {
			val baseState = existing ?: ReplyThreadState(replies = comment.replies)
			repliesMap[comment.id] = baseState.copy(isLoading = true)
			publishNativeItems()
			runCatchingCancellable {
				communityRepository.getReplies(
					manga = manga,
					comment = comment,
					chapter = effectiveChapter,
					page = 1,
				)
			}.onSuccess { pageResult ->
				val existingById = comment.replies.associateBy { it.id }
				val rawLoaded = pageResult.comments.ifEmpty { comment.replies }.map { item ->
					val prev = existingById[item.id]
					if (prev != null && item.replies.isEmpty() && prev.replies.isNotEmpty()) {
						item.copy(
							replies = prev.replies,
							repliesCount = maxOf(item.repliesCount, prev.repliesCount),
						)
					} else {
						item
					}
				}
				val loaded = normalizeRepliesList(
					parentId = comment.id,
					incoming = rawLoaded,
				)
				repliesMap[comment.id] = ReplyThreadState(
					replies = loaded,
					isExpanded = true,
					isLoading = false,
					hasNextPage = pageResult.hasNextPage,
					nextPage = pageResult.page + 1,
					nextCursor = pageResult.nextCursor,
				)
				publishNativeItems()
			}.onFailure { error ->
				error.printStackTraceDebug()
				if (comment.replies.isNotEmpty()) {
					repliesMap[comment.id] = ReplyThreadState(
						replies = comment.replies,
						isExpanded = true,
						isLoading = false,
					)
				} else {
					repliesMap[comment.id] = baseState.copy(isLoading = false)
					handleActionError(error)
				}
				publishNativeItems()
			}
		}
	}

	fun loadMoreReplies(parentComment: SourceComment) {
		val thread = repliesMap[parentComment.id] ?: return
		if (thread.isLoading || !thread.hasNextPage) {
			return
		}
		launchJob(Dispatchers.Default) {
			repliesMap[parentComment.id] = thread.copy(isLoading = true)
			publishNativeItems()
			runCatchingCancellable {
				communityRepository.getReplies(
					manga = manga,
					comment = parentComment,
					chapter = effectiveChapter,
					page = thread.nextPage,
					cursor = thread.nextCursor,
				)
			}.onSuccess { pageResult ->
				val merged = normalizeRepliesList(
					parentId = parentComment.id,
					incoming = mergeComments(thread.replies, pageResult.comments),
				)
				repliesMap[parentComment.id] = thread.copy(
					replies = merged,
					isLoading = false,
					hasNextPage = pageResult.hasNextPage,
					nextPage = pageResult.page + 1,
					nextCursor = pageResult.nextCursor,
				)
				publishNativeItems()
			}.onFailure { error ->
				error.printStackTraceDebug()
				repliesMap[parentComment.id] = thread.copy(isLoading = false)
				publishNativeItems()
				handleActionError(error)
			}
		}
	}

	fun startReply(comment: SourceComment) {
		_nativeState.update { it.copy(composerMode = ComposerMode.Reply(comment)) }
	}

	fun startEdit(comment: SourceComment) {
		_nativeState.update { it.copy(composerMode = ComposerMode.Edit(comment)) }
		onPrefillComposer.call(comment.body)
	}

	fun cancelCompose() {
		_nativeState.update { it.copy(composerMode = ComposerMode.NewComment) }
	}

	fun submitComposer(rawText: String, isSpoiler: Boolean) {
		val text = rawText.trim()
		if (text.isEmpty() || _nativeState.value.isSubmitting) {
			return
		}
		val mode = _nativeState.value.composerMode
		launchJob(Dispatchers.Default) {
			_nativeState.update { it.copy(isSubmitting = true) }
			runCatchingCancellable {
				when (mode) {
					is ComposerMode.NewComment -> {
						val created = communityRepository.postComment(
							manga = manga,
							text = text,
							chapter = effectiveChapter,
							parentComment = null,
							isSpoiler = isSpoiler,
						)
						_nativeState.update { state ->
							val pinned = state.comments.filter { it.isPinned }
							val regular = state.comments.filterNot { it.isPinned || it.id == created.id }
							val updatedList = pinned + created + regular
							state.copy(
								comments = updatedList,
								totalCount = (state.totalCount ?: state.comments.size) + 1,
								composerMode = ComposerMode.NewComment,
							)
						}
					}

					is ComposerMode.Reply -> {
						val parent = mode.parentComment
						val created = communityRepository.postComment(
							manga = manga,
							text = text,
							chapter = effectiveChapter,
							parentComment = parent,
							isSpoiler = isSpoiler,
						)
						val existingThread = repliesMap[parent.id] ?: ReplyThreadState(
							replies = parent.replies,
							isExpanded = true,
						)
						val mergedReplies = mergeComments(existingThread.replies, listOf(created))
						repliesMap[parent.id] = existingThread.copy(
							replies = mergedReplies,
							isExpanded = true,
						)
						for ((threadParentId, thread) in repliesMap) {
							if (threadParentId != parent.id) {
								val updatedThreadReplies = updateCommentInTree(thread.replies, parent.id) { item ->
									item.copy(
										repliesCount = maxOf(item.repliesCount + 1, mergedReplies.size),
										replies = mergedReplies,
									)
								}
								if (updatedThreadReplies !== thread.replies) {
									repliesMap[threadParentId] = thread.copy(replies = updatedThreadReplies)
								}
							}
						}
						_nativeState.update { state ->
							val updatedList = updateCommentInTree(state.comments, parent.id) { item ->
								item.copy(
									repliesCount = maxOf(item.repliesCount + 1, mergedReplies.size),
									replies = mergedReplies,
								)
							}
							state.copy(
								comments = updatedList,
								totalCount = state.totalCount?.plus(1),
								composerMode = ComposerMode.NewComment,
							)
						}
					}

					is ComposerMode.Edit -> {
						val updated = communityRepository.editComment(
							manga = manga,
							comment = mode.comment,
							newText = text,
							chapter = effectiveChapter,
						)
						replaceCommentInState(updated)
						_nativeState.update { it.copy(composerMode = ComposerMode.NewComment) }
					}
				}
			}.onSuccess {
				_nativeState.update { it.copy(isSubmitting = false) }
				publishNativeItems()
				onCommentPosted.call(Unit)
				onCommunityChanged.call(Unit)
				refreshInfo(force = true)
			}.onFailure { error ->
				error.printStackTraceDebug()
				_nativeState.update { it.copy(isSubmitting = false) }
				handleActionError(error)
			}
		}
	}

	fun deleteComment(comment: SourceComment) {
		launchJob(Dispatchers.Default) {
			runCatchingCancellable {
				communityRepository.deleteComment(manga, comment, effectiveChapter)
			}.onSuccess {
				removeCommentFromState(comment)
				publishNativeItems()
				onMessage.call(R.string.community_comment_deleted)
				onCommunityChanged.call(Unit)
				refreshInfo(force = true)
			}.onFailure { error ->
				error.printStackTraceDebug()
				handleActionError(error)
			}
		}
	}

	fun toggleLike(comment: SourceComment, isLike: Boolean) {
		if (!likingCommentIds.add(comment.id)) {
			return
		}
		publishNativeItems()
		launchJob(Dispatchers.Default) {
			runCatchingCancellable {
				communityRepository.toggleCommentLike(
					manga = manga,
					comment = comment,
					isLike = isLike,
					chapter = effectiveChapter,
				)
			}.onSuccess { updated ->
				likingCommentIds.remove(comment.id)
				replaceCommentInState(updated)
				publishNativeItems()
			}.onFailure { error ->
				error.printStackTraceDebug()
				likingCommentIds.remove(comment.id)
				publishNativeItems()
				handleActionError(error)
			}
		}
	}

	fun loadWidgetContext(force: Boolean = false) {
		if (!hasWidgetTab) {
			return
		}
		if (!force && _widgetState.value.context != null) {
			return
		}
		widgetLoadedOnce = true
		loadWidgetJob?.cancel()
		loadWidgetJob = launchJob(Dispatchers.Default) {
			_widgetState.update { it.copy(isLoading = true, error = null) }
			runCatchingCancellable {
				communityRepository.resolveWidgetContext(manga, effectiveChapter)
			}.onSuccess { ctx ->
				_widgetState.value = WidgetCommentsUiState(
					isLoading = false,
					context = ctx,
					error = if (ctx == null) IllegalStateException("Comment widget unavailable") else null,
				)
			}.onFailure { error ->
				error.printStackTraceDebug()
				_widgetState.value = WidgetCommentsUiState(
					isLoading = false,
					context = _widgetState.value.context,
					error = error,
				)
			}
		}
	}

	private fun loadComments(reset: Boolean, isRefresh: Boolean = false) {
		if (!hasNativeTab) {
			return
		}
		nativeLoadedOnce = true
		loadCommentsJob?.cancel()
		loadCommentsJob = launchJob(Dispatchers.Default) {
			val sort = _nativeState.value.sort
			_nativeState.update {
				it.copy(
					isLoading = reset && !isRefresh && it.comments.isEmpty(),
					isRefreshing = isRefresh,
					isLoadingMore = false,
					error = null,
				)
			}
			runCatchingCancellable {
				communityRepository.getComments(
					manga = manga,
					chapter = effectiveChapter,
					page = 1,
					sort = sort,
					cursor = null,
				)
			}.onSuccess { pageResult ->
				if (reset) {
					repliesMap.clear()
					synchronized(translationLock) {
						translationEpoch += 1
						translatedCommentBodies.clear()
						showingTranslatedCommentIds.clear()
						translatingCommentIds.clear()
					}
				}
				cacheWidgetFromPageIfMissing(pageResult.widgetContext)
				val normalizedComments = normalizeCommentTree(pageResult.comments)
				_nativeState.update {
					it.copy(
						isLoading = false,
						isRefreshing = false,
						error = null,
						comments = normalizedComments,
						hasNextPage = pageResult.hasNextPage,
						nextPage = pageResult.page + 1,
						nextCursor = pageResult.nextCursor,
						totalCount = pageResult.totalCount,
					)
				}
				publishNativeItems()
			}.onFailure { error ->
				error.printStackTraceDebug()
				_nativeState.update {
					it.copy(
						isLoading = false,
						isRefreshing = false,
						error = error,
					)
				}
				publishNativeItems()
			}
		}
	}

	private fun refreshInfo(force: Boolean) {
		launchJob(Dispatchers.Default) {
			val info = runCatchingCancellable {
				communityRepository.getInfo(manga, effectiveChapter, force = force)
			}.onFailure {
				it.printStackTraceDebug()
			}.getOrNull()
			if (info != null) {
				_nativeState.update { it.copy(info = info) }
			}
		}
	}

	private fun cacheWidgetFromPageIfMissing(widgetContext: org.koitharu.kotatsu.parsers.model.community.SourceWidgetContext?) {
		if (widgetContext != null && _widgetState.value.context == null) {
			_widgetState.value = WidgetCommentsUiState(isLoading = false, context = widgetContext)
		}
	}

	private fun replaceCommentInState(updated: SourceComment) {
		_nativeState.update { state ->
			state.copy(comments = updateCommentInTree(state.comments, updated.id) { updated })
		}
		for ((parentId, thread) in repliesMap) {
			val mapped = updateCommentInTree(thread.replies, updated.id) { updated }
			if (mapped !== thread.replies) {
				repliesMap[parentId] = thread.copy(replies = mapped)
			}
		}
		synchronized(translationLock) {
			translatedCommentBodies.remove(updated.id)
			showingTranslatedCommentIds.remove(updated.id)
			translatingCommentIds.remove(updated.id)
		}
	}

	private fun removeCommentFromState(target: SourceComment) {
		var removedTopLevel = false
		var decrementedParentId: String? = null
		_nativeState.update { state ->
			val filteredTop = state.comments.filterNot {
				val match = it.id == target.id
				if (match) removedTopLevel = true
				match
			}.map { item ->
				val result = removeCommentFromTree(item, target.id)
				if (result.second && decrementedParentId == null) {
					decrementedParentId = item.id
				}
				result.first
			}
			state.copy(
				comments = filteredTop,
				totalCount = if (removedTopLevel) state.totalCount?.let { (it - 1).coerceAtLeast(0) } else state.totalCount,
			)
		}
		repliesMap.remove(target.id)
		for ((parentId, thread) in repliesMap) {
			if (thread.replies.any { it.id == target.id }) {
				val remaining = thread.replies.filterNot { it.id == target.id }
				repliesMap[parentId] = thread.copy(replies = remaining)
				if (decrementedParentId == null) {
					_nativeState.update { state ->
						state.copy(
							comments = updateCommentInTree(state.comments, parentId) { item ->
								item.copy(repliesCount = (item.repliesCount - 1).coerceAtLeast(remaining.size))
							},
						)
					}
				}
			} else {
				val updatedReplies = thread.replies.map { removeCommentFromTree(it, target.id).first }
				repliesMap[parentId] = thread.copy(replies = updatedReplies)
			}
		}
	}

	private fun publishNativeItems() {
		_nativeState.update { state ->
			val (translatedCopy, showingCopy, translatingCopy) = synchronized(translationLock) {
				Triple(
					HashMap(translatedCommentBodies),
					HashSet(showingTranslatedCommentIds),
					HashSet(translatingCommentIds),
				)
			}
			val built = ArrayList<SourceCommentListItem>(state.comments.size * 2)
			fun appendCommentNode(comment: SourceComment, depth: Int) {
				val thread = repliesMap[comment.id]
				val isExpanded = thread?.isExpanded == true
				val isLoadingReplies = thread?.isLoading == true
				built.add(
					SourceCommentListItem.CommentItem(
						comment = comment,
						depth = depth,
						isSpoilerRevealed = comment.id in revealedSpoilerIds,
						isRepliesExpanded = isExpanded,
						isLoadingReplies = isLoadingReplies,
						isLiking = comment.id in likingCommentIds,
						formattedTime = formatTime(comment),
						capabilities = capabilities,
						translatedBody = translatedCopy[comment.id],
						isShowingTranslation = comment.id in showingCopy,
						isTranslating = comment.id in translatingCopy,
					),
				)
				if (isExpanded && thread != null) {
					for (reply in thread.replies) {
						appendCommentNode(reply, depth + 1)
					}
					if (thread.hasNextPage) {
						built.add(
							SourceCommentListItem.LoadMoreRepliesItem(
								parentComment = comment,
								isLoading = thread.isLoading,
								depth = depth + 1,
							),
						)
					}
				}
			}
			for (comment in state.comments) {
				appendCommentNode(comment, depth = 0)
			}
			if (state.hasNextPage) {
				built.add(SourceCommentListItem.LoadMoreCommentsItem(isLoading = state.isLoadingMore))
			}
			state.copy(items = built)
		}
	}

	private fun updateCommentInTree(
		comments: List<SourceComment>,
		targetId: String,
		transform: (SourceComment) -> SourceComment,
	): List<SourceComment> {
		var changed = false
		val mapped = comments.map { item ->
			if (item.id == targetId) {
				changed = true
				transform(item)
			} else if (item.replies.isNotEmpty()) {
				val updatedReplies = updateCommentInTree(item.replies, targetId, transform)
				if (updatedReplies !== item.replies) {
					changed = true
					item.copy(replies = updatedReplies)
				} else {
					item
				}
			} else {
				item
			}
		}
		return if (changed) mapped else comments
	}

	private fun removeCommentFromTree(
		comment: SourceComment,
		targetId: String,
	): Pair<SourceComment, Boolean> {
		if (comment.replies.isEmpty()) return comment to false
		var changed = false
		val filtered = ArrayList<SourceComment>(comment.replies.size)
		for (reply in comment.replies) {
			if (reply.id == targetId) {
				changed = true
			} else {
				val (updatedChild, childChanged) = removeCommentFromTree(reply, targetId)
				if (childChanged) changed = true
				filtered.add(updatedChild)
			}
		}
		return if (changed) {
			comment.copy(
				replies = filtered,
				repliesCount = (comment.repliesCount - 1).coerceAtLeast(filtered.size),
			) to true
		} else {
			comment to false
		}
	}

	private fun mergeComments(existing: List<SourceComment>, incoming: List<SourceComment>): List<SourceComment> {
		if (incoming.isEmpty()) return existing
		val seen = existing.mapTo(HashSet(existing.size)) { it.id }
		val result = ArrayList<SourceComment>(existing.size + incoming.size)
		result.addAll(existing)
		for (item in incoming) {
			if (seen.add(item.id)) {
				result.add(item)
			}
		}
		return result
	}

	private fun formatTime(comment: SourceComment): CharSequence? {
		comment.createdAtText?.takeIf { it.isNotBlank() }?.let { return it }
		val epoch = comment.createdAtEpochMs?.takeIf { it > 0L } ?: return null
		return DateUtils.getRelativeTimeSpanString(
			epoch,
			System.currentTimeMillis(),
			DateUtils.MINUTE_IN_MILLIS,
			DateUtils.FORMAT_ABBREV_RELATIVE,
		)
	}

	private fun resolveActiveAppLanguageCode(settings: AppSettings): String {
		val runtimeLocale = runCatching {
			AppCompatDelegate.getApplicationLocales().takeUnless { it.isEmpty }?.get(0)
		}.getOrNull()
		val chosenLocale = runtimeLocale
			?: settings.appLocales.takeUnless { it.isEmpty }?.get(0)
			?: LocaleListCompat.getAdjustedDefault().takeUnless { it.isEmpty }?.get(0)
			?: Locale.getDefault()
		return resolveTargetLanguageFromLocale(chosenLocale)
	}

	private fun handleActionError(error: Throwable) {
		if (error is AuthRequiredException) {
			onAuthRequired.call(error.source)
		} else {
			errorEvent.call(error)
		}
	}

	companion object {
		const val ARG_MANGA = "manga"
		const val ARG_CHAPTER = "chapter"

		internal fun normalizeRepliesList(
			parentId: String,
			incoming: List<SourceComment>,
		): List<SourceComment> {
			if (incoming.isEmpty()) return emptyList()
			return normalizeCommentTree(
				incoming.map { c ->
					if (c.parentId.isNullOrBlank()) c.copy(parentId = parentId) else c
				},
			)
		}

		internal fun normalizeCommentTree(comments: List<SourceComment>): List<SourceComment> {
			if (comments.isEmpty()) return emptyList()
			val byId = LinkedHashMap<String, SourceComment>(comments.size * 2)
			fun collect(node: SourceComment, fallbackParentId: String?) {
				val resolvedParent = node.parentId?.takeIf { it.isNotBlank() && it != "0" } ?: fallbackParentId
				val normalizedNode = if (resolvedParent != node.parentId) {
					node.copy(parentId = resolvedParent)
				} else {
					node
				}
				val existing = byId[node.id]
				if (existing == null) {
					byId[node.id] = normalizedNode.copy(replies = emptyList())
				} else {
					val mergedParent = existing.parentId ?: resolvedParent
					byId[node.id] = existing.copy(
						parentId = mergedParent,
						repliesCount = maxOf(existing.repliesCount, normalizedNode.repliesCount),
					)
				}
				for (child in node.replies) {
					collect(child, node.id)
				}
			}
			for (comment in comments) {
				collect(comment, null)
			}

			val childrenByParent = LinkedHashMap<String, MutableList<String>>()
			val topLevelIds = ArrayList<String>()
			for ((id, node) in byId) {
				val pid = node.parentId?.takeIf { it.isNotBlank() && it != "0" && it != id && it in byId }
				if (pid != null) {
					childrenByParent.getOrPut(pid) { ArrayList() }.add(id)
				} else {
					topLevelIds.add(id)
				}
			}

			val visited = HashSet<String>(byId.size)
			fun buildSubtree(id: String): SourceComment? {
				if (!visited.add(id)) return null
				val node = byId[id] ?: return null
				val nested = childrenByParent[id].orEmpty().mapNotNull { buildSubtree(it) }
				return node.copy(
					replies = nested,
					repliesCount = maxOf(node.repliesCount, nested.size),
				)
			}

			return topLevelIds.mapNotNull { buildSubtree(it) }
		}

		internal fun resolveTargetLanguageFromLocale(locale: Locale): String {
			val tag = locale.toLanguageTag()
			if (tag.startsWith("zh-hant", ignoreCase = true)) {
				return "zh-TW"
			}
			val normalizedTag = TranslationLanguages.normalizeTargetCode(tag)
			if (TranslationLanguages.findTargetLanguage(normalizedTag) != null) {
				return normalizedTag
			}
			val langOnly = TranslationLanguages.normalizeTargetCode(locale.language)
			return TranslationLanguages.findTargetLanguage(langOnly)?.code ?: "en"
		}
	}
}
