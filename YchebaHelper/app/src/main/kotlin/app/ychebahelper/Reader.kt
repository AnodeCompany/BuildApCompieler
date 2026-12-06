package app.ychebahelper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

private class RendererHolder { var r: PdfRenderer? = null }

/** PdfRenderer умеет читать только обычный файл, поэтому один раз копируем учебник из assets во внутреннюю память. */
private fun prepareBook(ctx: Context, book: Book): File {
    val dir = File(ctx.filesDir, "books").apply { mkdirs() }
    val out = File(dir, book.id + ".pdf")
    val len = runCatching { ctx.assets.openFd(book.asset).use { it.length } }.getOrDefault(-1L)
    if (out.exists() && out.length() > 0 && (len < 0 || out.length() == len)) return out
    val tmp = File(dir, book.id + ".tmp")
    ctx.assets.open(book.asset).use { i -> tmp.outputStream().use { o -> i.copyTo(o, 1 shl 16) } }
    out.delete()
    tmp.renameTo(out)
    return out
}

private fun renderPage(r: PdfRenderer, i: Int, width: Int): Bitmap {
    val p = r.openPage(i)
    try {
        val h = (width.toFloat() * p.height / p.width).toInt().coerceAtLeast(1)
        val b = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888)
        b.eraseColor(android.graphics.Color.WHITE)
        p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return b
    } finally {
        p.close()
    }
}

@Composable
fun ReaderScreen(
    book: Book, startIdx: Int, offset: Int,
    onClose: () -> Unit, onIdx: (Int) -> Unit, onOffset: (Int) -> Unit, onAddHw: (Int) -> Unit
) {
    val ctx = LocalContext.current
    val holder = remember { RendererHolder() }
    val mutex = remember { Mutex() }
    val cache = remember { LruCache<Int, Bitmap>(3) }
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var count by remember { mutableIntStateOf(1) }
    var idx by remember { mutableIntStateOf(startIdx) }
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var jump by remember { mutableStateOf(false) }
    var calib by remember { mutableStateOf(false) }
    var off by remember { mutableIntStateOf(offset) }

    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val targetW = (LocalContext.current.resources.displayMetrics.widthPixels * 2).coerceIn(900, 1800)

    LaunchedEffect(book.id) {
        try {
            val f = withContext(Dispatchers.IO) { prepareBook(ctx, book) }
            withContext(Dispatchers.IO) {
                holder.r = PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY))
            }
            count = holder.r!!.pageCount
            idx = idx.coerceIn(0, count - 1)
            ready = true
        } catch (e: Throwable) {
            error = e.message ?: "Не удалось открыть учебник"
        }
    }
    DisposableEffect(book.id) {
        onDispose { runBlocking { mutex.withLock { holder.r?.close(); holder.r = null } } }
    }
    LaunchedEffect(idx, ready) {
        if (!ready) return@LaunchedEffect
        scale = 1f; pan = Offset.Zero
        onIdx(idx)
        val got = cache.get(idx) ?: withContext(Dispatchers.IO) {
            mutex.withLock { holder.r?.let { renderPage(it, idx, targetW) } }
        }?.also { cache.put(idx, it) }
        if (got != null) bmp = got
        val n = idx + 1
        if (n < count && cache.get(n) == null) {
            withContext(Dispatchers.IO) {
                mutex.withLock { holder.r?.let { renderPage(it, n, targetW) } }
            }?.let { cache.put(n, it) }
        }
    }

    fun printed(i: Int) = i + 1 - off
    fun label(i: Int) = printed(i).let { if (it >= 1) "стр. $it" else "вступление" }
    fun go(i: Int) { idx = i.coerceIn(0, (count - 1).coerceAtLeast(0)) }

    Column(Modifier.fillMaxSize().background(Color(0xFF202124)).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Default.ArrowBack, "Назад", tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(book.title, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1)
                Text("${label(idx)} · файл ${idx + 1}/$count", color = Color(0xFFB0B7C3), fontSize = 12.sp)
            }
            TextButton({ jump = true }, enabled = ready) { Text("Перейти") }
            TextButton({ onAddHw(printed(idx).coerceAtLeast(1)) }, enabled = ready) { Text("+ ДЗ") }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().clipToBounds().onSizeChanged { box = it }
                .pointerInput(ready) {
                    detectTapGestures(
                        onDoubleTap = { if (scale > 1f) { scale = 1f; pan = Offset.Zero } else scale = 2.5f },
                        onTap = { p ->
                            if (scale <= 1f) {
                                if (p.x < size.width * 0.22f) go(idx - 1) else if (p.x > size.width * 0.78f) go(idx + 1)
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pn, zoom, _ ->
                        val ns = (scale * zoom).coerceIn(1f, 6f)
                        scale = ns
                        val mx = box.width * (ns - 1f) / 2f
                        val my = box.height * (ns - 1f) / 2f
                        pan = Offset((pan.x + pn.x).coerceIn(-mx, mx), (pan.y + pn.y).coerceIn(-my, my))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val b = bmp
            when {
                error != null -> Text(error!!, color = Color.White, modifier = Modifier.padding(24.dp))
                b == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.White)
                    Text("Готовлю учебник…\nпри первом открытии это занимает несколько секунд", color = Color(0xFFB0B7C3),
                        modifier = Modifier.padding(16.dp), fontSize = 13.sp)
                }
                else -> Image(
                    b.asImageBitmap(), null,
                    Modifier.fillMaxSize().graphicsLayer(scaleX = scale, scaleY = scale, translationX = pan.x, translationY = pan.y),
                    contentScale = ContentScale.Fit
                )
            }
        }
        var slider by remember(idx) { mutableFloatStateOf(idx.toFloat()) }
        if (ready && count > 1) Slider(
            slider, { slider = it }, Modifier.padding(horizontal = 16.dp),
            valueRange = 0f..(count - 1).toFloat(), onValueChangeFinished = { go(slider.toInt()) }
        )
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton({ go(idx - 1) }, enabled = ready && idx > 0) { Icon(Icons.Default.KeyboardArrowLeft, null); Text("Назад") }
            Text(label(idx), color = Color.White, fontSize = 16.sp, modifier = Modifier.clickable { jump = true })
            FilledTonalButton({ go(idx + 1) }, enabled = ready && idx < count - 1) { Text("Вперёд"); Icon(Icons.Default.KeyboardArrowRight, null) }
        }
    }

    if (jump) {
        var t by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { jump = false },
            title = { Text("Перейти к странице") },
            text = {
                Column {
                    OutlinedTextField(t, { t = it.filter(Char::isDigit).take(4) }, label = { Text("Номер страницы учебника") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    TextButton({ jump = false; calib = true }) { Text("Номера не совпадают с печатными?") }
                }
            },
            confirmButton = { TextButton({ t.toIntOrNull()?.let { go(it - 1 + off) }; jump = false }) { Text("Открыть") } },
            dismissButton = { TextButton({ jump = false }) { Text("Отмена") } }
        )
    }
    if (calib) {
        var t by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { calib = false },
            title = { Text("Настроить нумерацию") },
            text = {
                Column {
                    Text("Какой номер напечатан на странице, которая сейчас открыта? (Если на ней номера нет — введите, каким он был бы.)", fontSize = 14.sp)
                    OutlinedTextField(t, { t = it.filter(Char::isDigit).take(4) }, label = { Text("Номер на странице") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
            },
            confirmButton = {
                TextButton({
                    t.toIntOrNull()?.let { off = idx + 1 - it; onOffset(off) }
                    calib = false
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton({ calib = false }) { Text("Отмена") } }
        )
    }
}
