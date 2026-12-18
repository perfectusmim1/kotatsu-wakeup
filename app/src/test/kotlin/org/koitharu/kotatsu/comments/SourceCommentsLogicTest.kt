package org.koitharu.kotatsu.comments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.parsers.model.community.SourceComment

class SourceCommentsLogicTest {

	private val stripHtml: (String) -> CharSequence = { html ->
		html.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
	}

	@Test
	fun `extracts standalone image url from body and clears link text`() {
		val comment = SourceComment(
			id = "1",
			authorName = "AliBaba33",
			body = "https://c3.skycdn.online/golge/comments/6ab01b/1795725850_test.jpg",
		)
		val parsed = SourceCommentContentParser.parse(comment, stripHtml)
		assertEquals("", parsed.text.toString())
		assertEquals(
			listOf("https://c3.skycdn.online/golge/comments/6ab01b/1795725850_test.jpg"),
			parsed.imageUrls,
		)
	}

	@Test
	fun `extracts image url alongside comment text`() {
		val comment = SourceComment(
			id = "2",
			authorName = "Reader",
			body = "Admin im romantizm tagi bitti\nhttps://c3.skycdn.online/golge/comments/a/b.jpg?w=400",
		)
		val parsed = SourceCommentContentParser.parse(comment, stripHtml)
		assertEquals("Admin im romantizm tagi bitti", parsed.text.toString())
		assertEquals(
			listOf("https://c3.skycdn.online/golge/comments/a/b.jpg?w=400"),
			parsed.imageUrls,
		)
	}

	@Test
	fun `extracts img tag from bodyHtml even when body is non-blank`() {
		val comment = SourceComment(
			id = "3",
			authorName = "OmegaUser",
			body = "me when I need to unlock",
			bodyHtml = """<p>me when I need to unlock</p><br/><img src="https://static.klipy.com/ii/demo.gif"/>""",
		)
		val parsed = SourceCommentContentParser.parse(comment, stripHtml)
		assertEquals("me when I need to unlock", parsed.text.toString())
		assertEquals(listOf("https://static.klipy.com/ii/demo.gif"), parsed.imageUrls)
	}

	@Test
	fun `deduplicates sticker url present in both body and bodyHtml`() {
		val url = "https://cdn.example.com/stickers/1.webp"
		val comment = SourceComment(
			id = "4",
			authorName = "StickerFan",
			body = url,
			bodyHtml = """<img src="$url" alt="sticker"/>""",
		)
		val parsed = SourceCommentContentParser.parse(comment, stripHtml)
		assertEquals("", parsed.text.toString())
		assertEquals(listOf(url), parsed.imageUrls)
	}

	@Test
	fun `normalizeCommentTree nests flat newest-first replies and multi-level chains`() {
		val flat = listOf(
			SourceComment(id = "r2", authorName = "U3", body = "second direct reply", parentId = "p1"),
			SourceComment(id = "r1_1", authorName = "U4", body = "nested reply", parentId = "r1"),
			SourceComment(id = "r1", authorName = "U2", body = "first direct reply", parentId = "p1", repliesCount = 1),
			SourceComment(id = "p1", authorName = "U1", body = "root comment", parentId = null, repliesCount = 2),
		)

		val tree = SourceCommentsViewModel.normalizeCommentTree(flat)
		assertEquals(1, tree.size)
		val root = tree.single()
		assertEquals("p1", root.id)
		assertEquals(2, root.replies.size)
		assertEquals(setOf("r1", "r2"), root.replies.map { it.id }.toSet())

		val r1 = root.replies.first { it.id == "r1" }
		assertEquals(1, r1.replies.size)
		assertEquals("r1_1", r1.replies.single().id)
		assertTrue(root.repliesCount >= 2)
	}
}
