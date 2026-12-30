package id.hixels.app

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

enum class Style(val label: String) { HIXEL("HixelS"), YOU("Material You"), GLASS("Liquid Glass"), AMOLED("AMOLED") }

val languages = mapOf("id" to "Indonesia", "en" to "English", "es" to "Español", "ja" to "日本語")

private val words = mapOf(
    "all" to "Semua|All|Todo|すべて", "new" to "Baru|New|Nuevo|新着",
    "rec" to "Rekomendasi|For you|Recomendado|おすすめ", "upd" to "Baru diperbarui|Recently updated|Actualizado|最近の更新",
    "banner" to "Jelajahi ribuan aplikasi open source|Explore open source apps|Explora apps libres|オープンソースを探そう",
    "search" to "Cari aplikasi|Search apps|Buscar apps|アプリを検索", "library" to "Koleksi|Library|Biblioteca|ライブラリ",
    "installed" to "Terpasang|Installed|Instaladas|インストール済み", "wish" to "Wishlist|Wishlist|Deseos|ほしい物",
    "updates" to "Pembaruan|Updates|Actualizaciones|更新", "empty" to "Belum ada|Nothing yet|Nada aún|まだありません",
    "settings" to "Pengaturan|Settings|Ajustes|設定", "install" to "Pasang|Install|Instalar|インストール",
    "open" to "Buka|Open|Abrir|開く", "about" to "Tentang aplikasi|About|Acerca de|概要",
    "translate" to "Terjemahkan|Translate|Traducir|翻訳", "more" to "Lebih banyak|More|Más|もっと見る",
    "versions" to "Versi|Versions|Versiones|バージョン", "refresh" to "Perbarui katalog|Refresh catalog|Actualizar|一覧を更新",
    "download" to "Mengunduh katalog|Downloading|Descargando|ダウンロード中", "process" to "Memproses:|Processing:|Procesando:|処理中:",
    "saving" to "Menyimpan|Saving|Guardando|保存中", "retry" to "Coba lagi|Retry|Reintentar|再試行",
    "failed" to "Gagal|Failed|Error|失敗"
)

fun t(key: String, lang: String) = words[key]!!.split("|")[languages.keys.indexOf(lang).coerceAtLeast(0)]

@Composable
fun AppTheme(style: Style, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val base = darkColorScheme(primary = Color(0xFF3D9BFF), onPrimary = Color.White, background = Color(0xFF141416),
        surface = Color(0xFF141416), surfaceVariant = Color(0xFF232529))
    val colors = when (style) {
        Style.HIXEL -> base
        Style.YOU -> if (Build.VERSION.SDK_INT >= 31) dynamicDarkColorScheme(ctx) else base
        Style.GLASS -> base.copy(background = Color(0xFF1B1E45), surfaceVariant = Color(0x33FFFFFF))
        Style.AMOLED -> base.copy(background = Color.Black, surfaceVariant = Color(0xFF151515))
    }
    MaterialTheme(colorScheme = colors) {
        Surface(Modifier.fillMaxSize(), color = colors.background, content = content)
    }
}
