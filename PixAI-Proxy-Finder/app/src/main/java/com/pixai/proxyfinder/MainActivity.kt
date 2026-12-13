package com.pixai.proxyfinder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.Locale
import kotlin.math.max

private val Purple = Color(0xFF8B5CF6)
private val Background = Color(0xFF120D1F)
private val Panel = Color(0xFF241A36)
private val Muted = Color(0xFFC5BBD6)

data class ProxyTest(
    val latencyMs: Long,
    val downloadMbps: Double,
    val downloadBytes: Long,
    val uploadMbps: Double?,
    val httpCode: Int,
    val detail: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PixAiApp() }
    }
}

@Composable
private fun PixAiApp() {
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("8080") }
    var downloadUrl by remember { mutableStateOf("https://speed.cloudflare.com/__down?bytes=5000000") }
    var uploadUrl by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("برای شروع، آدرس و پورت پراکسی مجاز خودت را وارد کن.") }
    var result by remember { mutableStateOf<ProxyTest?>(null) }
    var config by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    MaterialTheme(colorScheme = darkColorScheme(primary = Purple, background = Background, surface = Panel)) {
        Column(
            Modifier.fillMaxSize().background(Background).verticalScroll(rememberScrollState()).padding(18.dp)
        ) {
            Text("PixAI", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
            Text("PROXY FINDER  •  ابزار تست پراکسی HTTP", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(20.dp))

            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("مشخصات پراکسی مجاز", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Field(host, { host = it }, "دامنه یا IP پراکسی")
                    Spacer(Modifier.height(8.dp))
                    Field(port, { port = it.filter(Char::isDigit).take(5) }, "پورت")
                    Spacer(Modifier.height(8.dp))
                    Field(downloadUrl, { downloadUrl = it }, "نشانی فایل تست دانلود")
                    Spacer(Modifier.height(8.dp))
                    Field(uploadUrl, { uploadUrl = it }, "نشانی تست آپلود (اختیاری؛ متعلق به خودت)")
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val cleanHost = host.trim()
                            val p = port.toIntOrNull()
                            val dUrl = runCatching { URL(downloadUrl.trim()) }.getOrNull()
                            val uText = uploadUrl.trim()
                            val uUrl = if (uText.isBlank()) null else runCatching { URL(uText) }.getOrNull()
                            if (cleanHost.isBlank() || p == null || p !in 1..65535) {
                                status = "دامنه/IP و پورت معتبر وارد کن."
                                return@Button
                            }
                            if (dUrl == null || dUrl.protocol !in listOf("http", "https") || dUrl.host.isBlank()) {
                                status = "نشانی دانلود باید HTTP یا HTTPS معتبر باشد."
                                return@Button
                            }
                            if (uText.isNotBlank() && (uUrl == null || uUrl.protocol !in listOf("http", "https") || uUrl.host.isBlank())) {
                                status = "نشانی آپلود معتبر نیست."
                                return@Button
                            }
                            busy = true
                            result = null
                            config = ""
                            status = "در حال آزمایش اتصال از مسیر پراکسی..."
                            scope.launch {
                                val tested = withContext(Dispatchers.IO) {
                                    testProxy(cleanHost, p, dUrl.toString(), uUrl?.toString())
                                }
                                result = tested
                                status = tested.detail
                                busy = false
                                if (tested.httpCode in 200..299) {
                                    config = buildV2RayConfig(cleanHost, p)
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Purple),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(if (busy) "در حال تست واقعی..." else "تست پراکسی و سرعت") }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(status, color = Muted, fontSize = 13.sp)
            result?.let { r ->
                Spacer(Modifier.height(12.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("نتیجهٔ تست", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Metric("زمان پاسخ از مسیر پراکسی", "${r.latencyMs} ms")
                        Metric("سرعت دانلود", String.format(Locale.US, "%.2f Mbps", r.downloadMbps))
                        Metric("حجم دریافت‌شده", "${r.downloadBytes} bytes")
                        Metric("کد HTTP", r.httpCode.toString())
                        Metric("سرعت آپلود", r.uploadMbps?.let { String.format(Locale.US, "%.2f Mbps", it) } ?: "تست نشده")
                        Text("سرعت دانلود از URL انتخابی و از داخل پراکسی اندازه‌گیری شده است؛ این عدد سرعت کل شبکه یا تضمین ناشناس‌بودن نیست.", color = Muted, fontSize = 11.sp)
                    }
                }
            }

            if (config.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("کانفیگ JSON برای V2RayNG", color = Color.White, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("این کانفیگ فقط برای پراکسی HTTP واردشده ساخته شده؛ اگر میزبان واقعاً پراکسی HTTP نباشد، اتصال برقرار نمی‌شود.", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(config)) }, modifier = Modifier.fillMaxWidth()) {
                            Text("کپی کانفیگ کامل JSON")
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("نکات مهم", color = Color.White, fontWeight = FontWeight.Bold)
            Text(
                "• فقط سرورهایی را آزمایش کن که مالکشان هستی یا مجوز تست داری.\n" +
                "• این برنامه IP تصادفی اینترنت را اسکن یا پراکسی ناشناس دیگران را جمع‌آوری نمی‌کند.\n" +
                "• آدرس DNS مثل 1.1.1.1 به‌تنهایی پراکسی HTTP نیست.\n" +
                "• برای آپلود، باید endpoint دریافت فایل روی سرور خودت داشته باشی.",
                color = Muted, fontSize = 12.sp
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        modifier = Modifier.fillMaxWidth(), singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            focusedBorderColor = Purple, unfocusedBorderColor = Muted,
            focusedLabelColor = Purple, unfocusedLabelColor = Muted,
            cursorColor = Purple
        )
    )
}

@Composable
private fun Metric(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Muted, fontSize = 13.sp)
        Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

private fun testProxy(host: String, port: Int, downloadUrl: String, uploadUrl: String?): ProxyTest {
    val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port))
    var conn: HttpURLConnection? = null
    val start = System.nanoTime()
    return try {
        conn = (URL(downloadUrl).openConnection(proxy) as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 20000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "PixAI-Proxy-Finder/1.1")
        }
        val code = conn.responseCode
        val latency = (System.nanoTime() - start) / 1_000_000
        if (code !in 200..299) {
            return ProxyTest(latency, 0.0, 0, null, code, "پراکسی پاسخ موفق نداد: HTTP $code")
        }
        var total = 0L
        val downloadStart = System.nanoTime()
        conn.inputStream.use { input ->
            val buffer = ByteArray(32 * 1024)
            while (total < 10L * 1024 * 1024) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
            }
        }
        val downloadSeconds = max((System.nanoTime() - downloadStart) / 1_000_000_000.0, 0.001)
        val downMbps = total * 8.0 / 1_000_000.0 / downloadSeconds
        conn.disconnect()
        conn = null

        val upMbps = if (uploadUrl != null) {
            val upConn = URL(uploadUrl).openConnection(proxy) as HttpURLConnection
            try {
                upConn.requestMethod = "POST"
                upConn.connectTimeout = 10000
                upConn.readTimeout = 20000
                upConn.doOutput = true
                upConn.setFixedLengthStreamingMode(512 * 1024)
                upConn.setRequestProperty("Content-Type", "application/octet-stream")
                val payload = ByteArray(16 * 1024) { 0x41 }
                val upStart = System.nanoTime()
                upConn.outputStream.use { out ->
                    repeat(32) { out.write(payload) }
                    out.flush()
                }
                val upCode = upConn.responseCode
                val elapsed = max((System.nanoTime() - upStart) / 1_000_000_000.0, 0.001)
                if (upCode in 200..299) (512 * 1024 * 8.0 / 1_000_000.0) / elapsed else null
            } finally { upConn.disconnect() }
        } else null

        ProxyTest(latency, downMbps, total, upMbps, code,
            if (upMbps == null && uploadUrl != null) "دانلود موفق بود؛ endpoint آپلود پاسخ موفق نداد." else "تست از مسیر پراکسی انجام شد.")
    } catch (e: Exception) {
        ProxyTest((System.nanoTime() - start) / 1_000_000, 0.0, 0, null, -1,
            "اتصال از مسیر پراکسی ناموفق بود: ${e.message ?: "خطای شبکه"}")
    } finally { conn?.disconnect() }
}

private fun buildV2RayConfig(host: String, port: Int): String {
    val dnsHosts = JSONObject()
        .put("domain:googleapis.cn", "googleapis.com")
        .put("dns.alidns.com", JSONArray().put("223.5.5.5").put("223.6.6.6"))
        .put("one.one.one.one", JSONArray().put("1.1.1.1").put("1.0.0.1"))
        .put("dns.google", JSONArray().put("8.8.8.8").put("8.8.4.4"))
        .put("dns.quad9.net", JSONArray().put("9.9.9.9").put("149.112.112.112"))

    val dns = JSONObject()
        .put("hosts", dnsHosts)
        .put("servers", JSONArray().put("1.1.1.1").put("8.8.8.8"))

    val socksSettings = JSONObject()
        .put("auth", "noauth").put("udp", true).put("userLevel", 8)

    val socksInbound = JSONObject()
        .put("listen", "127.0.0.1").put("port", 10808).put("protocol", "socks")
        .put("settings", socksSettings)
        .put("sniffing", JSONObject().put("enabled", true).put("destOverride", JSONArray().put("http").put("tls")))
        .put("tag", "socks")

    val httpServer = JSONObject().put("address", host).put("port", port)
    val httpOutbound = JSONObject()
        .put("protocol", "http")
        .put("settings", JSONObject().put("servers", JSONArray().put(httpServer)))
        .put("streamSettings", JSONObject().put("network", "tcp"))
        .put("tag", "proxy")

    val direct = JSONObject().put("protocol", "freedom")
        .put("settings", JSONObject().put("domainStrategy", "UseIP")).put("tag", "direct")
    val block = JSONObject().put("protocol", "blackhole")
        .put("settings", JSONObject().put("response", JSONObject().put("type", "http"))).put("tag", "block")

    val rules = JSONArray()
        .put(JSONObject().put("type", "field").put("ip", JSONArray().put("geoip:private")).put("outboundTag", "direct"))
        .put(JSONObject().put("type", "field").put("domain", JSONArray().put("geosite:private")).put("outboundTag", "direct"))
        .put(JSONObject().put("type", "field").put("network", "udp").put("port", "443").put("outboundTag", "block"))

    return JSONObject()
        .put("remarks", "PixAI HTTP Proxy")
        .put("dns", dns)
        .put("inbounds", JSONArray().put(socksInbound))
        .put("log", JSONObject().put("loglevel", "warning"))
        .put("outbounds", JSONArray().put(httpOutbound).put(direct).put(block))
        .put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", rules))
        .toString(2)
}
