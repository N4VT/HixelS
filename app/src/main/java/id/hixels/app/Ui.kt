package id.hixels.app

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

enum class Style(val label: String) { YOU("Material You"), GLASS("Liquid Glass"), AMOLED("AMOLED"), BRUTAL("Neo-Brutalism") }

val languages = mapOf("id" to "Indonesia", "en" to "English", "es" to "Español", "ja" to "日本語")

// Urutan: id, en, es, ja
private val words = mapOf(
    "search" to listOf("Cari aplikasi", "Search apps", "Buscar apps", "アプリを検索"),
    "install" to listOf("Pasang", "Install", "Instalar", "インストール"),
    "translate" to listOf("Terjemahkan", "Translate", "Traducir", "翻訳"),
    "original" to listOf("Teks asli", "Original text", "Texto original", "原文"),
    "back" to listOf("Kembali", "Back", "Volver", "戻る"),
    "settings" to listOf("Pengaturan", "Settings", "Ajustes", "設定"),
    "refresh" to listOf("Perbarui katalog", "Refresh catalog", "Actualizar catálogo", "一覧を更新"),
    "loading" to listOf("Memuat…", "Loading…", "Cargando…", "読み込み中…"),
    "download" to listOf("Mengunduh katalog", "Downloading catalog", "Descargando catálogo", "一覧をダウンロード中"),
    "process" to listOf("Memproses aplikasi:", "Processing apps:", "Procesando apps:", "アプリを処理中:"),
    "saving" to listOf("Menyimpan katalog", "Saving catalog", "Guardando catálogo", "一覧を保存中"),
    "retry" to listOf("Coba lagi", "Retry", "Reintentar", "再試行"),
    "failed" to listOf("Gagal", "Failed", "Error", "失敗")
)

fun t(key: String, lang: String) = words[key]!![languages.keys.indexOf(lang).coerceAtLeast(0)]

@Composable
fun AppTheme(style: Style, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val colors = when (style) {
        Style.YOU -> if (Build.VERSION.SDK_INT >= 31) {
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        } else base
        Style.GLASS -> darkColorScheme(primary = Color(0xFF9BE7FF), background = Color.Transparent, surface = Color(0xFF1B2450))
        Style.AMOLED -> darkColorScheme(primary = Color(0xFF80E8B0), background = Color.Black, surface = Color.Black)
        Style.BRUTAL -> lightColorScheme(primary = Color.Black, onPrimary = Color.White, background = Color(0xFFFFE14D), surface = Color.White)
    }
    MaterialTheme(colorScheme = colors) {
        val bg = if (style == Style.GLASS)
            Brush.linearGradient(listOf(Color(0xFF0B1030), Color(0xFF443A8F), Color(0xFF0E6B78)))
        else Brush.linearGradient(listOf(colors.background, colors.background))
        Box(Modifier.fillMaxSize().background(bg)) {
            CompositionLocalProvider(LocalContentColor provides colors.onSurface, content = content)
        }
    }
}

@Composable
fun Panel(style: Style, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(when (style) { Style.GLASS -> 28.dp; Style.BRUTAL -> 0.dp; else -> 16.dp })
    Surface(
        modifier = modifier.fillMaxWidth(), shape = shape,
        color = when (style) {
            Style.GLASS -> Color.White.copy(alpha = .13f)
            Style.YOU -> MaterialTheme.colorScheme.surfaceVariant
            else -> MaterialTheme.colorScheme.surface
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = when (style) {
            Style.GLASS -> BorderStroke(1.dp, Color.White.copy(alpha = .35f))
            Style.BRUTAL -> BorderStroke(3.dp, Color.Black)
            Style.AMOLED -> BorderStroke(1.dp, Color(0xFF333333))
            else -> null
        }, content = content
    )
}
