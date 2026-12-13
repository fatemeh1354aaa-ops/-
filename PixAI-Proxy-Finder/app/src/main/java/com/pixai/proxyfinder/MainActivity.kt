package com.pixai.proxyfinder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private val Purple = Color(0xFF8B5CF6)
private val Background = Color(0xFF120D1F)
private val SurfaceDark = Color(0xFF211832)
private val Muted = Color(0xFFB8AFC9)

data class ProbeResult(
    val url: String,
    val latencyMs: Long,
    val downloadMbps: Double,
    val bytes: Long,
    val ok: Boolean,
    val note: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PixAiApp() }
    }
}

@Composable
private fun PixAiApp() {
    var target by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("آدرس سرور مجاز را وارد کن.") }
    var result by remember { mutableStateOf<ProbeResult?>(null) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Purple,
        background = Background,
        surface = SurfaceDark
    )) {
        Column(
            Modifier.fillMaxSize().background(Background).padding(20.dp)
        ) {
            Text("PixAI", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
            Text("PROXY FINDER  •  ابزار آزمایش اتصال", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(24.dp))

            Card(colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("آزمایش سرور", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text("نشانی کامل HTTP یا HTTPS سروری را وارد کن که اجازهٔ آزمایش آن را داری. برای سنجش دانلود، بهتر است نشانی یک فایل آزمایشی بزرگ باشد.", color = Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("مثلاً https://your-server.example/test.bin") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Purple,
                            unfocusedBorderColor = Muted,
                            focusedLabelColor = Purple,
                            unfocusedLabelColor = Muted
                        )
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            val input = target.trim()
                            if (busy) return@Button
                            val parsed = runCatching { URL(input) }.getOrNull()
                            if (parsed == null || parsed.protocol !in listOf("http", "https") || parsed.host.isNullOrBlank()) {
                                status = "نشانی معتبر HTTP یا HTTPS وارد کن."
                                return@Button
                            }
                            busy = true
                            result = null
                            status = "در حال اتصال و اندازه‌گیری..."
                            scope.launch {
                                val tested = withContext(Dispatchers.IO) { runProbe(input) }
                                result = tested
                                status = if (tested.ok) "آزمایش تمام شد." else tested.note
                                busy = false
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Purple),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (busy) "در حال آزمایش..." else "شروع تست واقعی")
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(status, color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))

            result?.let { r ->
                Card(colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(if (r.ok) "✓ اتصال برقرار شد" else "✕ اتصال ناموفق",
                            color = if (r.ok) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
                            fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Spacer(Modifier.height(12.dp))
                        Metric("زمان پاسخ", "${r.latencyMs} ms")
                        Metric("سرعت دریافت", String.format(Locale.US, "%.2f Mbps", r.downloadMbps))
                        Metric("داده دریافت‌شده", "${r.bytes} bytes")
                        Spacer(Modifier.height(8.dp))
                        Text("سرعت فقط برای همین درخواست و همین مسیر اندازه‌گیری شده و لزوماً سرعت کل پراکسی نیست.", color = Muted, fontSize = 11.sp)
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = {
                            clipboard.setText(AnnotatedString(r.url))
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text("کپی نشانی")
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Text("راهنما", color = Color.White, fontWeight = FontWeight.Bold)
            Text("این نسخه IP تصادفی اینترنت را اسکن نمی‌کند. IP حدسی ممکن است متعلق به دیگران باشد. برای تست دقیق‌تر، یک endpoint آزمایشی تحت مالکیت خودت وارد کن.", color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Muted, fontSize = 14.sp)
        Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

private fun runProbe(address: String): ProbeResult {
    var connection: HttpURLConnection? = null
    val start = System.nanoTime()
    return try {
        connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 15000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "PixAI-Proxy-Finder/1.0")
        }
        val code = connection.responseCode
        val latency = (System.nanoTime() - start) / 1_000_000
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        var total = 0L
        val buffer = ByteArray(16 * 1024)
        val downloadStart = System.nanoTime()
        stream?.use { input ->
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                // Limit a single measurement to 8 MiB.
                if (total >= 8L * 1024 * 1024) break
            }
        }
        val seconds = ((System.nanoTime() - downloadStart).coerceAtLeast(1L)) / 1_000_000_000.0
        val mbps = if (total > 0) (total * 8.0 / 1_000_000.0) / seconds else 0.0
        ProbeResult(address, latency, mbps, total, code in 200..299,
            if (code in 200..299) "HTTP $code" else "پاسخ HTTP: $code")
    } catch (e: Exception) {
        ProbeResult(address, (System.nanoTime() - start) / 1_000_000, 0.0, 0, false,
            "خطا: ${e.message ?: "اتصال برقرار نشد"}")
    } finally {
        connection?.disconnect()
    }
}
