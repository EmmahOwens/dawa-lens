package com.dawainnovation.lens.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.feature.dawagpt.DawaGPTViewModel
import com.dawainnovation.lens.ui.theme.DawaFontFamilies
import com.dawainnovation.lens.ui.theme.DawaTheme

/**
 * Standard GitHub-Flavored Markdown (GFM) renderer for all AI-generated prose across Dawa Lens.
 * Supports `#`–`####` headings, `**bold**`, `*italic*`, `` `inline code` ``, fenced code blocks,
 * bullet & numbered lists, blockquotes (`>`), GFM tables, horizontal dividers, and clickable
 * internal (`/route`) or external (`https://`) links.
 */
@Composable
fun DawaMarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    color: Color = DawaTheme.palette.foreground,
    textColor: Color? = null,
    fontSize: TextUnit = 14.5.sp,
    lineHeight: TextUnit = 21.sp,
    blockSpacing: Dp = 8.dp,
    onNavigateRoute: ((String) -> Unit)? = null,
) {
    val resolvedColor = textColor ?: color
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val uriHandler = LocalUriHandler.current
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    if (blocks.isEmpty()) return

    val baseStyle = typo.body.copy(
        color = resolvedColor,
        fontSize = fontSize,
        lineHeight = lineHeight,
    )
    val codeBg = if (palette.isDark) Color.White.copy(alpha = 0.10f) else palette.secondary
    val linkColor = palette.primary

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(blockSpacing),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val hStyle: TextStyle = when (block.level) {
                        1 -> typo.displaySmall.copy(fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = resolvedColor)
                        2 -> typo.body.copy(fontSize = 16.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = resolvedColor)
                        3 -> typo.body.copy(fontSize = 15.sp, lineHeight = 20.5.sp, fontWeight = FontWeight.SemiBold, color = resolvedColor)
                        else -> typo.body.copy(fontSize = 14.sp, lineHeight = 19.5.sp, fontWeight = FontWeight.SemiBold, color = resolvedColor)
                    }
                    Text(
                        text = buildInlineMarkdown(block.text, resolvedColor, codeBg, linkColor, onNavigateRoute, uriHandler::openUri),
                        style = hStyle,
                        modifier = Modifier.padding(top = if (block.level <= 2) 4.dp else 2.dp),
                    )
                }

                is MdBlock.Paragraph -> {
                    Text(
                        text = buildInlineMarkdown(block.text, resolvedColor, codeBg, linkColor, onNavigateRoute, uriHandler::openUri),
                        style = baseStyle,
                    )
                }

                is MdBlock.BulletList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        block.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "•",
                                    style = baseStyle.copy(color = palette.primary, fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    text = buildInlineMarkdown(item, resolvedColor, codeBg, linkColor, onNavigateRoute, uriHandler::openUri),
                                    style = baseStyle,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                is MdBlock.OrderedList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        block.items.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "${idx + 1}.",
                                    style = baseStyle.copy(
                                        fontFamily = DawaFontFamilies.JetBrainsMono,
                                        fontSize = (fontSize.value - 1.5f).sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.primary,
                                    ),
                                )
                                Text(
                                    text = buildInlineMarkdown(item, resolvedColor, codeBg, linkColor, onNavigateRoute, uriHandler::openUri),
                                    style = baseStyle,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                is MdBlock.Blockquote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(10.dp))
                            .background(codeBg.copy(alpha = 0.55f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(palette.primary),
                        )
                        Text(
                            text = buildInlineMarkdown(block.text, resolvedColor.copy(alpha = 0.88f), codeBg, linkColor, onNavigateRoute, uriHandler::openUri),
                            style = baseStyle.copy(fontStyle = FontStyle.Italic),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }

                is MdBlock.CodeFence -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(codeBg)
                            .border(1.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        Text(
                            text = block.code,
                            style = typo.caption.copy(
                                fontFamily = DawaFontFamilies.JetBrainsMono,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = resolvedColor,
                            ),
                        )
                    }
                }

                is MdBlock.Table -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, palette.border.copy(alpha = 0.8f), RoundedCornerShape(12.dp)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(codeBg)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            block.headers.forEach { h ->
                                Text(
                                    text = buildInlineMarkdown(h, resolvedColor, codeBg, linkColor, onNavigateRoute, uriHandler::openUri),
                                    style = typo.caption.copy(fontWeight = FontWeight.SemiBold, color = resolvedColor),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        block.rows.forEach { row ->
                            HorizontalDivider(color = palette.border.copy(alpha = 0.6f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                block.headers.indices.forEach { colIdx ->
                                    val cell = row.getOrElse(colIdx) { "" }
                                    Text(
                                        text = buildInlineMarkdown(cell, resolvedColor, codeBg, linkColor, onNavigateRoute, uriHandler::openUri),
                                        style = typo.caption.copy(color = resolvedColor.copy(alpha = 0.9f)),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }

                MdBlock.Divider -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = palette.border.copy(alpha = 0.75f),
                    )
                }
            }
        }
    }
}

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class BulletList(val items: List<String>) : MdBlock
    data class OrderedList(val items: List<String>) : MdBlock
    data class Blockquote(val text: String) : MdBlock
    data class CodeFence(val code: String) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock
    data object Divider : MdBlock
}

private val HEADING_REGEX = Regex("^(#{1,4})\\s+(.+)$")
private val BULLET_REGEX = Regex("^\\s*[-*•]\\s+(.+)$")
private val ORDERED_REGEX = Regex("^\\s*\\d+[.)]\\s+(.+)$")
private val DIVIDER_REGEX = Regex("^\\s*([-*_]){3,}\\s*$")
private val TABLE_SEP_REGEX = Regex("^\\|?[\\s:-]+(\\|[\\s:-]+)+\\|?$")

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    if (raw.isBlank()) return emptyList()
    val lines = raw.replace("\r\n", "\n").lines()
    val blocks = ArrayList<MdBlock>()
    var i = 0

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // Code fence ```
        if (trimmed.startsWith("```")) {
            val codeLines = ArrayList<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            if (i < lines.size) i++
            blocks.add(MdBlock.CodeFence(codeLines.joinToString("\n").trimEnd()))
            continue
        }

        // Divider
        if (DIVIDER_REGEX.matches(trimmed)) {
            blocks.add(MdBlock.Divider)
            i++
            continue
        }

        // Heading
        val hMatch = HEADING_REGEX.matchEntire(trimmed)
        if (hMatch != null) {
            blocks.add(MdBlock.Heading(hMatch.groupValues[1].length, hMatch.groupValues[2].trim()))
            i++
            continue
        }

        // GFM Table
        if (trimmed.contains("|") && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1].trim())) {
            val headers = splitTableRow(trimmed)
            i += 2
            val rows = ArrayList<List<String>>()
            while (i < lines.size && lines[i].trim().contains("|") && lines[i].trim().isNotEmpty()) {
                rows.add(splitTableRow(lines[i].trim()))
                i++
            }
            if (headers.isNotEmpty()) {
                blocks.add(MdBlock.Table(headers, rows))
                continue
            }
        }

        // Blockquote
        if (trimmed.startsWith(">")) {
            val qLines = ArrayList<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                qLines.add(lines[i].trim().removePrefix(">").trim())
                i++
            }
            blocks.add(MdBlock.Blockquote(qLines.joinToString(" ")))
            continue
        }

        // Bullet list
        if (BULLET_REGEX.matches(line)) {
            val items = ArrayList<String>()
            while (i < lines.size) {
                val bm = BULLET_REGEX.matchEntire(lines[i]) ?: break
                items.add(bm.groupValues[1].trim())
                i++
            }
            blocks.add(MdBlock.BulletList(items))
            continue
        }

        // Ordered list
        if (ORDERED_REGEX.matches(line)) {
            val items = ArrayList<String>()
            while (i < lines.size) {
                val om = ORDERED_REGEX.matchEntire(lines[i]) ?: break
                items.add(om.groupValues[1].trim())
                i++
            }
            blocks.add(MdBlock.OrderedList(items))
            continue
        }

        // Standard paragraph (collect contiguous plain lines)
        val pLines = ArrayList<String>()
        while (i < lines.size) {
            val cur = lines[i]
            val curTrim = cur.trim()
            if (curTrim.isEmpty() ||
                curTrim.startsWith("```") ||
                curTrim.startsWith(">") ||
                DIVIDER_REGEX.matches(curTrim) ||
                HEADING_REGEX.matches(curTrim) ||
                BULLET_REGEX.matches(cur) ||
                ORDERED_REGEX.matches(cur) ||
                (curTrim.contains("|") && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1].trim()))
            ) {
                break
            }
            pLines.add(curTrim)
            i++
        }
        if (pLines.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(pLines.joinToString("\n")))
        } else {
            i++
        }
    }

    return blocks
}

private fun splitTableRow(row: String): List<String> =
    row.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }

private val INLINE_TOKEN_REGEX = Regex(
    "(\\[([^\\]]+)]\\(([^)]+)\\))|(`([^`]+)`)|(\\*\\*\\*(.+?)\\*\\*\\*)|(\\*\\*(.+?)\\*\\*|__(.+?)__)|(~~(.+?)~~)|(\\*(?!\\s)(.+?)(?<!\\s)\\*|_(?!\\s)(.+?)(?<!\\s)_)"
)

private fun buildInlineMarkdown(
    text: String,
    baseColor: Color,
    codeBg: Color,
    linkColor: Color,
    onNavigateRoute: ((String) -> Unit)?,
    onOpenExternal: (String) -> Unit,
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val groups = match.groupValues
        when {
            // [Label](target)
            groups[1].isNotEmpty() -> {
                val label = groups[2]
                val target = groups[3].trim()
                val linkStyles = TextLinkStyles(
                    style = SpanStyle(
                        color = linkColor,
                        fontWeight = FontWeight.Medium,
                        textDecoration = TextDecoration.Underline,
                    )
                )
                withLink(
                    LinkAnnotation.Clickable(
                        tag = target,
                        styles = linkStyles,
                        linkInteractionListener = {
                            if (target.startsWith("/") && onNavigateRoute != null) {
                                DawaGPTViewModel.resolveInternalComposeRoute(target)?.let(onNavigateRoute)
                            } else if (target.startsWith("http://") || target.startsWith("https://")) {
                                runCatching { onOpenExternal(target) }
                            } else if (onNavigateRoute != null) {
                                DawaGPTViewModel.resolveInternalComposeRoute(target)?.let(onNavigateRoute)
                            }
                        },
                    )
                ) {
                    append(label)
                }
            }
            // `code`
            groups[4].isNotEmpty() -> {
                withStyle(
                    SpanStyle(
                        fontFamily = DawaFontFamilies.JetBrainsMono,
                        fontSize = 12.5.sp,
                        background = codeBg,
                        color = baseColor,
                    )
                ) {
                    append(" ${groups[5]} ")
                }
            }
            // ***bold italic***
            groups[6].isNotEmpty() -> {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic)) {
                    append(groups[7])
                }
            }
            // **bold** or __bold__
            groups[8].isNotEmpty() -> {
                val inner = groups[9].ifEmpty { groups[10] }
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(inner)
                }
            }
            // ~~strikethrough~~
            groups[11].isNotEmpty() -> {
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    append(groups[12])
                }
            }
            // *italic* or _italic_
            groups[13].isNotEmpty() -> {
                val inner = groups[14].ifEmpty { groups[15] }
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(inner)
                }
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}
