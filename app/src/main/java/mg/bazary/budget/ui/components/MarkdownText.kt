package mg.bazary.budget.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

/**
 * Rendu Markdown léger, pensé pour les réponses de l'IA et les petits écrans :
 * gras/italique/code, titres, listes, citations, blocs de code et tableaux.
 * Aucune dépendance externe.
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val blocks = remember(markdown) { parseMarkdown(markdown) }
    val codeBackground = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Paragraph ->
                    InlineText(block.text, style, color, codeBackground)
                is MdBlock.Heading ->
                    InlineText(
                        text = block.text,
                        style = when (block.level) {
                            1 -> MaterialTheme.typography.titleMedium
                            2 -> MaterialTheme.typography.titleSmall
                            else -> style.copy(fontWeight = FontWeight.SemiBold)
                        },
                        color = color,
                        codeBackground = codeBackground,
                    )
                is MdBlock.ListItem ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Text(block.marker, style = style, color = color)
                        Box(modifier = Modifier.width(6.dp))
                        InlineText(block.text, style, color, codeBackground, Modifier.weight(1f))
                    }
                is MdBlock.Code ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(codeBackground)
                            .padding(8.dp)
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = block.text,
                            style = MaterialTheme.typography.bodySmall
                                .copy(fontFamily = FontFamily.Monospace),
                            color = color,
                        )
                    }
                is MdBlock.Quote ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text("▎", style = style, color = color)
                        Box(modifier = Modifier.width(4.dp))
                        InlineText(
                            block.text,
                            style.copy(fontStyle = FontStyle.Italic),
                            color,
                            codeBackground,
                            Modifier.weight(1f),
                        )
                    }
                MdBlock.Rule -> HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                is MdBlock.Table -> TableBlock(block, style, color)
            }
        }
    }
}

// ------------------------------------------------------------------ inline

@Composable
private fun InlineText(
    text: String,
    style: TextStyle,
    color: Color,
    codeBackground: Color,
    modifier: Modifier = Modifier,
) {
    val annotated = remember(text, color, codeBackground) {
        inlineMarkdown(text, color, codeBackground)
    }
    Text(text = annotated, modifier = modifier, style = style, color = color)
}

private fun inlineMarkdown(text: String, color: Color, codeBackground: Color): AnnotatedString =
    buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) || text.startsWith("__", i) -> {
                    val token = text.substring(i, i + 2)
                    val end = text.indexOf(token, i + 2)
                    if (end > i) {
                        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                        append(text.substring(i + 2, end))
                        pop()
                        i = end + 2
                    } else {
                        append(text[i])
                        i++
                    }
                }
                text.startsWith("~~", i) -> {
                    val end = text.indexOf("~~", i + 2)
                    if (end > i) {
                        pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                        append(text.substring(i + 2, end))
                        pop()
                        i = end + 2
                    } else {
                        append(text[i])
                        i++
                    }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i) {
                        pushStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = codeBackground,
                            ),
                        )
                        append(text.substring(i + 1, end))
                        pop()
                        i = end + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }
                text[i] == '*' || text[i] == '_' -> {
                    val token = text[i]
                    val end = text.indexOf(token, i + 1)
                    if (end > i) {
                        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                        append(text.substring(i + 1, end))
                        pop()
                        i = end + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }
                text[i] == '[' -> {
                    val closeLabel = text.indexOf("](", i)
                    val closeUrl = if (closeLabel > i) text.indexOf(')', closeLabel + 2) else -1
                    if (closeLabel > i && closeUrl > closeLabel) {
                        pushStyle(
                            SpanStyle(
                                color = color,
                                textDecoration = TextDecoration.Underline,
                            ),
                        )
                        append(text.substring(i + 1, closeLabel))
                        pop()
                        i = closeUrl + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }
                else -> {
                    append(text[i])
                    i++
                }
            }
        }
    }

// ------------------------------------------------------------------ blocks

private sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class Heading(val level: Int, val text: String) : MdBlock
    data class ListItem(val marker: String, val text: String) : MdBlock
    data class Code(val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Table(val header: List<String>, val rows: List<List<String>>) : MdBlock
    data object Rule : MdBlock
}

private val bulletRegex = Regex("^[-*+]\\s+.*")
private val numberedRegex = Regex("^\\d+[.)]\\s+.*")
private val ruleRegex = Regex("^([-*_])(\\s*\\1){2,}$")

private fun parseMarkdown(raw: String): List<MdBlock> {
    val lines = sanitize(raw).lines()
    val blocks = mutableListOf<MdBlock>()
    val paragraph = StringBuilder()

    fun flushParagraph() {
        if (paragraph.isNotBlank()) blocks += MdBlock.Paragraph(paragraph.toString().trim())
        paragraph.clear()
    }

    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()
        when {
            trimmed.startsWith("```") -> {
                flushParagraph()
                i++
                val code = mutableListOf<String>()
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    code += lines[i]
                    i++
                }
                i++
                blocks += MdBlock.Code(code.joinToString("\n"))
            }
            isTableStart(lines, i) -> {
                flushParagraph()
                val (table, next) = parseTable(lines, i)
                blocks += table
                i = next
            }
            trimmed.startsWith("#") -> {
                flushParagraph()
                val level = trimmed.takeWhile { it == '#' }.length
                blocks += MdBlock.Heading(level, trimmed.drop(level).trim())
                i++
            }
            ruleRegex.matches(trimmed) -> {
                flushParagraph()
                blocks += MdBlock.Rule
                i++
            }
            trimmed.startsWith(">") -> {
                flushParagraph()
                blocks += MdBlock.Quote(trimmed.removePrefix(">").trim())
                i++
            }
            bulletRegex.matches(trimmed) -> {
                flushParagraph()
                val marker = Regex("^[-*+]\\s+").find(trimmed)?.value.orEmpty()
                blocks += MdBlock.ListItem("•", trimmed.removePrefix(marker).trim())
                i++
            }
            numberedRegex.matches(trimmed) -> {
                flushParagraph()
                val marker = trimmed.takeWhile { !it.isWhitespace() }
                blocks += MdBlock.ListItem(marker, trimmed.removePrefix(marker).trim())
                i++
            }
            trimmed.isEmpty() -> {
                flushParagraph()
                i++
            }
            else -> {
                if (paragraph.isNotEmpty()) paragraph.append(' ')
                paragraph.append(trimmed)
                i++
            }
        }
    }
    flushParagraph()
    return blocks
}

private fun sanitize(raw: String): String = raw
    .replace("\r\n", "\n")
    .replace(Regex("(?i)<br\\s*/?>"), "\n")
    // Références de citations de la recherche web Groq (【1†L3-L13】).
    .replace(Regex("【[^】]*】"), "")
    .replace(Regex("(?i)</?(b|i|u|p|div|span|strong|em|code|pre|ul|ol|li|h[1-6])(\\s[^>]*)?>"), "")
    .trim()

private fun isTableSeparator(line: String): Boolean {
    val t = line.trim()
    return t.contains('|') &&
        t.all { it == '|' || it == '-' || it == ':' || it.isWhitespace() } &&
        t.contains('-')
}

private fun isTableStart(lines: List<String>, index: Int): Boolean =
    lines[index].contains('|') &&
        index + 1 < lines.size &&
        isTableSeparator(lines[index + 1])

private fun splitRow(line: String): List<String> =
    line.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

private fun parseTable(lines: List<String>, start: Int): Pair<MdBlock.Table, Int> {
    val header = splitRow(lines[start])
    val rows = mutableListOf<List<String>>()
    var i = start + 2
    while (i < lines.size && lines[i].contains('|') && lines[i].isNotBlank()) {
        rows += splitRow(lines[i])
        i++
    }
    return MdBlock.Table(header, rows) to i
}

// ------------------------------------------------------------------ tables

@Composable
private fun TableBlock(table: MdBlock.Table, style: TextStyle, color: Color) {
    val columns = maxOf(table.header.size, table.rows.maxOfOrNull { it.size } ?: 0)
    if (columns == 0) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)),
    ) {
        TableRow(table.header, columns, style, color, header = true)
        table.rows.forEach { row ->
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            TableRow(row, columns, style, color, header = false)
        }
    }
}

@Composable
private fun TableRow(
    cells: List<String>,
    columns: Int,
    style: TextStyle,
    color: Color,
    header: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (header) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                else Color.Transparent,
            )
            .padding(horizontal = 6.dp, vertical = 5.dp),
    ) {
        for (column in 0 until columns) {
            InlineText(
                text = cells.getOrElse(column) { "" },
                style = if (header) style.copy(fontWeight = FontWeight.SemiBold) else style,
                color = color,
                codeBackground = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 3.dp),
            )
        }
    }
}
