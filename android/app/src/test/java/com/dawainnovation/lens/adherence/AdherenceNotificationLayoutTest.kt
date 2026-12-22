package com.dawainnovation.lens.adherence

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AdherenceNotificationLayoutTest {

    private val allowedRemoteViewTags = setOf(
        "LinearLayout",
        "FrameLayout",
        "RelativeLayout",
        "GridLayout",
        "TextView",
        "ImageView",
        "Button",
        "ImageButton",
        "ProgressBar",
        "Chronometer",
        "TextClock",
        "CheckBox",
        "RadioButton",
        "RadioGroup",
        "Switch",
        "ViewFlipper",
        "ListView",
        "GridView",
        "StackView",
        "AdapterViewFlipper",
        "ViewStub",
    )

    private fun resolveLayoutFile(fileName: String): File {
        val candidates = listOf(
            File("src/main/res/layout/$fileName"),
            File("app/src/main/res/layout/$fileName"),
            File("android/app/src/main/res/layout/$fileName"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate layout XML '$fileName' from working dir '${File(".").absolutePath}'")
    }

    private fun collectTags(node: Node, out: MutableList<String>) {
        if (node is Element) {
            out += node.tagName
        }
        val children = node.childNodes
        for (i in 0 until children.length) {
            collectTags(children.item(i), out)
        }
    }

    private fun assertRemoteViewSafe(fileName: String) {
        val file = resolveLayoutFile(fileName)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val tags = mutableListOf<String>()
        collectTags(doc.documentElement, tags)

        assertTrue("Expected at least one element in $fileName", tags.isNotEmpty())
        assertFalse("Plain <View> crashes RemoteViews inflation in $fileName", tags.contains("View"))
        val disallowed = tags.filterNot { it in allowedRemoteViewTags }
        assertTrue(
            "Layout $fileName contains non-@RemoteView tag(s): $disallowed",
            disallowed.isEmpty(),
        )
    }

    @Test
    fun compactCountdownNotificationUsesOnlyRemoteViewTags() {
        assertRemoteViewSafe("notification_countdown_compact.xml")
    }

    @Test
    fun expandedCountdownNotificationUsesOnlyRemoteViewTags() {
        assertRemoteViewSafe("notification_countdown_expanded.xml")
    }
}
