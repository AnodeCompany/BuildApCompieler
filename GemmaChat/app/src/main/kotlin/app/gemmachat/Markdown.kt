package app.gemmachat

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface Block
data class Para(val text: String) : Block
data class Heading(val level: Int, val text: String) : Block
data class Bullet(val marker: String, val text: String, val indent: Int) : Block
data class Code(val lang: String, val code: String) : Block

private val headingRe = Regex("^(#{1,6})\\s+(.*)$")
private val bulletRe = Regex("^(\\s*)([-*•]|\\d+[.)])\\s+(.*)$")

fun parseBlocks(src: String): List<Block> {
    val out = ArrayList<Block>()
    val lines = src.split("\n")
    val para = ArrayList<String>()
    fun flush() { if (para.isNotEmpty()) { out += Para(para.joinToString("\n")); para.clear() } }
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val tr = line.trimStart()
        if (tr.startsWith("```")) {
            flush()
            val lang = tr.removePrefix("```").trim()
            val code = ArrayList<String>()
            i++
            while (i < lines.size && !lines[i].trimStart().startsWith("```")) { code += lines[i]; i++ }
            out += Code(lang, code.joinToString("\n"))
            i++
            continue
        }
        val h = headingRe.matchEntire(tr)
        val b = bulletRe.matchEntire(line)
        when {
            line.isBlank() -> flush()
            h != null -> { flush(); out += Heading(h.groupValues[1].length, h.groupValues[2]) }
            b != null -> { flush(); out += Bullet(b.groupValues[2], b.groupValues[3], b.groupValues[1].length / 2) }
            else -> para += line
        }
        i++
    }
    flush()
    return out
}

fun inlineMd(s: String, codeBg: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < s.length) {
        when {
            s.startsWith("**", i) -> {
                val e = s.indexOf("**", i + 2)
                if (e > i + 2) { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(s.substring(i + 2, e)) }; i = e + 2 }
                else { append("**"); i += 2 }
            }
            s[i] == '`' -> {
                val e = s.indexOf('`', i + 1)
                if (e > i + 1) {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, fontSize = 14.sp)) { append(s.substring(i + 1, e)) }
                    i = e + 1
                } else { append('`'); i++ }
            }
            s[i] == '*' && i + 1 < s.length && s[i + 1] != ' ' -> {
                val e = s.indexOf('*', i + 1)
                if (e > i + 1 && s[e - 1] != ' ') {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(s.substring(i + 1, e)) }
                    i = e + 1
                } else { append('*'); i++ }
            }
            else -> { append(s[i]); i++ }
        }
    }
}

@Composable
fun Markdown(text: String, modifier: Modifier = Modifier) {
    val blocks = remember(text) { parseBlocks(text) }
    val cs = MaterialTheme.colorScheme
    val ty = MaterialTheme.typography
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { b ->
            when (b) {
                is Para -> Text(inlineMd(b.text, cs.surfaceContainerHighest), style = ty.bodyLarge, lineHeight = 24.sp)
                is Heading -> Text(
                    inlineMd(b.text, cs.surfaceContainerHighest),
                    style = when (b.level) { 1 -> ty.headlineSmall; 2 -> ty.titleLarge; else -> ty.titleMedium },
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp),
                )
                is Bullet -> Row(Modifier.padding(start = (b.indent * 12).dp)) {
                    val m = if (b.marker.length == 1 && b.marker[0] in "-*•") "•" else b.marker
                    Text(m, style = ty.bodyLarge, modifier = Modifier.width(24.dp))
                    Text(inlineMd(b.text, cs.surfaceContainerHighest), style = ty.bodyLarge, lineHeight = 24.sp, modifier = Modifier.weight(1f))
                }
                is Code -> CodeBlock(b)
            }
        }
    }
}

@Composable
fun CodeBlock(b: Code) {
    val clip = LocalClipboardManager.current
    val cs = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(12.dp), color = cs.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(b.lang.ifBlank { "code" }, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                TextButton(onClick = { clip.setText(AnnotatedString(b.code)) }) { Text("Копировать") }
            }
            Text(
                b.code, fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp,
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            )
        }
    }
}
