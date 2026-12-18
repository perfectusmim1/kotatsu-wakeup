package org.koitharu.kotatsu.comments

import androidx.core.text.HtmlCompat
import org.koitharu.kotatsu.parsers.model.community.SourceComment

internal data class ParsedCommentContent(
	val text: CharSequence,
	val imageUrls: List<String>,
)

internal object SourceCommentContentParser {

	private val IMG_TAG_REGEX = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
	private val IMG_ATTR_REGEX = Regex(
		"""\b(data-original-src|data-src|data-original|data-lazy-src|src)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""",
		RegexOption.IGNORE_CASE,
	)
	private val MARKDOWN_IMAGE_REGEX = Regex("""!\[[^\]]*\]\((https?://[^\s)]+)\)""", RegexOption.IGNORE_CASE)
	private val DIRECT_IMAGE_URL_REGEX = Regex(
		"""https?://[^\s<>"'()\[\]]+?\.(?:jpg|jpeg|png|webp|gif|avif)(?:\?[^\s<>"'()\[\]]*)?(?:#[^\s<>"'()\[\]]*)?""",
		RegexOption.IGNORE_CASE,
	)
	private val HORIZONTAL_SPACES_REGEX = Regex("""[ \t]{2,}""")
	private val MULTI_NEWLINES_REGEX = Regex("""\n{3,}""")

	private val ATTR_PRIORITY = listOf(
		"data-original-src",
		"data-src",
		"data-original",
		"data-lazy-src",
		"src",
	)

	fun parse(
		comment: SourceComment,
		htmlToPlainText: (String) -> CharSequence = ::defaultHtmlToPlainText,
	): ParsedCommentContent = parseRaw(comment.body, comment.bodyHtml, htmlToPlainText)

	fun parseRaw(
		body: String,
		bodyHtml: String?,
		htmlToPlainText: (String) -> CharSequence = ::defaultHtmlToPlainText,
	): ParsedCommentContent {
		val images = LinkedHashSet<String>()

		if (!bodyHtml.isNullOrBlank()) {
			for (match in IMG_TAG_REGEX.findAll(bodyHtml)) {
				extractImgUrl(match.value)?.let { images.add(it) }
			}
		}

		val baseText: CharSequence = if (body.isNotBlank()) {
			body
		} else if (!bodyHtml.isNullOrBlank()) {
			val withoutImgs = IMG_TAG_REGEX.replace(bodyHtml, " ").trim()
			if (withoutImgs.isNotEmpty()) htmlToPlainText(withoutImgs).trim() else ""
		} else {
			""
		}

		val rawStr = baseText.toString()
		val hasMarkdownImg = MARKDOWN_IMAGE_REGEX.containsMatchIn(rawStr)
		val hasDirectImg = DIRECT_IMAGE_URL_REGEX.containsMatchIn(rawStr)

		val finalText: CharSequence = if (!hasMarkdownImg && !hasDirectImg) {
			baseText
		} else {
			var cleaned = MARKDOWN_IMAGE_REGEX.replace(rawStr) { m ->
				normalizeImageUrl(m.groupValues[1])?.let(images::add)
				""
			}
			cleaned = DIRECT_IMAGE_URL_REGEX.replace(cleaned) { m ->
				normalizeImageUrl(m.value)?.let(images::add)
				""
			}
			cleaned.lines()
				.map { line -> HORIZONTAL_SPACES_REGEX.replace(line, " ").trim() }
				.joinToString("\n")
				.let { MULTI_NEWLINES_REGEX.replace(it, "\n\n").trim() }
		}

		return ParsedCommentContent(
			text = finalText,
			imageUrls = images.toList(),
		)
	}

	private fun extractImgUrl(imgTag: String): String? {
		val attrs = HashMap<String, String>()
		for (m in IMG_ATTR_REGEX.findAll(imgTag)) {
			val key = m.groupValues[1].lowercase()
			val value = m.groupValues[2].ifEmpty { m.groupValues[3] }.ifEmpty { m.groupValues[4] }
			if (value.isNotBlank()) {
				attrs.putIfAbsent(key, value)
			}
		}
		for (key in ATTR_PRIORITY) {
			val candidate = attrs[key] ?: continue
			normalizeImageUrl(candidate)?.let { return it }
		}
		return null
	}

	private fun normalizeImageUrl(raw: String): String? {
		val unescaped = raw.trim()
			.replace("&amp;", "&")
			.replace("&#038;", "&")
			.replace("&quot;", "\"")
		if (unescaped.isEmpty() || unescaped.startsWith("data:", ignoreCase = true)) {
			return null
		}
		return when {
			unescaped.startsWith("http://", ignoreCase = true) ||
				unescaped.startsWith("https://", ignoreCase = true) -> unescaped
			unescaped.startsWith("//") -> "https:$unescaped"
			else -> null
		}
	}

	private fun defaultHtmlToPlainText(html: String): CharSequence {
		return HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT).trim()
	}
}
