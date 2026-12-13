package com.soliman.noor

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

/**
 * Carrying his data across the move to the Play build.
 *
 * Play signs the app with Google's key, so the Play build cannot install over the copy he sideloads:
 * he has to remove it once, and without this that would wipe his prayer log, where he stopped in the
 * Quran, his bookmarks, the wird counter and every setting. Export writes all of that to one JSON
 * file he chooses; import reads it back on the new install.
 */
object DataTransfer {
    private val FILES = listOf(
        "noor_settings", "noor_quran", "noor_adhan", "noor_library",
        "noor_prophet_text", "noor_tracker", "noor_oasis", "noor_adhkar"
    )

    fun export(ctx: Context, uri: Uri): Int {
        val root = JSONObject()
        root.put("app", "masira")
        root.put("format", 1)
        root.put("exportedAt", System.currentTimeMillis())
        val prefs = JSONObject()
        var keys = 0
        for (name in FILES) {
            val sp = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
            val one = JSONObject()
            for ((k, v) in sp.all) {
                when (v) {
                    is Boolean -> one.put(k, JSONObject().put("b", v))
                    is Int -> one.put(k, JSONObject().put("i", v))
                    is Long -> one.put(k, JSONObject().put("l", v))
                    is Float -> one.put(k, JSONObject().put("f", v.toDouble()))
                    is String -> one.put(k, JSONObject().put("s", v))
                    is Set<*> -> {
                        val arr = org.json.JSONArray()
                        v.forEach { arr.put(it.toString()) }
                        one.put(k, JSONObject().put("ss", arr))
                    }
                }
                keys++
            }
            prefs.put(name, one)
        }
        root.put("prefs", prefs)
        ctx.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(root.toString().toByteArray(Charsets.UTF_8))
        } ?: return 0
        return keys
    }

    /** Returns how many values were restored; 0 means the file was not a Masira backup. */
    fun import(ctx: Context, uri: Uri): Int {
        val text = ctx.contentResolver.openInputStream(uri)?.use {
            it.readBytes().toString(Charsets.UTF_8)
        } ?: return 0
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            return 0
        }
        if (root.optString("app") != "masira") return 0
        val prefs = root.optJSONObject("prefs") ?: return 0
        var keys = 0
        for (name in FILES) {
            val one = prefs.optJSONObject(name) ?: continue
            val editor = ctx.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            for (k in one.keys()) {
                val v = one.optJSONObject(k) ?: continue
                when {
                    v.has("b") -> editor.putBoolean(k, v.getBoolean("b"))
                    v.has("i") -> editor.putInt(k, v.getInt("i"))
                    v.has("l") -> editor.putLong(k, v.getLong("l"))
                    v.has("f") -> editor.putFloat(k, v.getDouble("f").toFloat())
                    v.has("s") -> editor.putString(k, v.getString("s"))
                    v.has("ss") -> {
                        val arr = v.getJSONArray("ss")
                        val set = LinkedHashSet<String>()
                        for (i in 0 until arr.length()) set.add(arr.getString(i))
                        editor.putStringSet(k, set)
                    }
                    else -> continue
                }
                keys++
            }
            editor.commit()
        }
        return keys
    }
}

/** The two rows that move his data from the sideloaded build to the Play one. */
@Composable
fun DataTransferCard() {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var status by remember { mutableStateOf("") }

    val save = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val n = runCatching { DataTransfer.export(ctx, uri) }.getOrDefault(0)
            status = if (n > 0) "تم التصدير: $n قيمة. احتفظ بالملف." else "التصدير ما نجحش."
        }
    }
    val open = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val n = runCatching { DataTransfer.import(ctx, uri) }.getOrDefault(0)
            status = if (n > 0) "تم الاستيراد: $n قيمة. اقفل التطبيق وافتحه تاني." else "الملف ده مش نسخة من مسيرة."
        }
    }

    Surface(shape = RoundedCornerShape(24.dp), color = colors.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("نقل بياناتك", color = colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(
                "نسخة بلاي مش بتتثبت فوق النسخة القديمة. صدّر بياناتك هنا قبل ما تشيل القديمة، " +
                    "وبعد ما تنزّل نسخة بلاي استوردها تاني: سجل الصلوات، موضع المصحف، العلامات، الورد، " +
                    "الأذكار، وإعدادات المدينة والصوت والوضع الداكن.",
                color = colors.onSurfaceVariant, fontSize = 12.sp
            )
            Row {
                TextButton(onClick = { save.launch("masira-backup.json") }) { Text("تصدير البيانات") }
                TextButton(onClick = { open.launch(arrayOf("application/json", "*/*")) }) { Text("استيراد البيانات") }
            }
            if (status.isNotEmpty()) {
                Text(status, color = colors.primary, fontSize = 12.sp)
            }
        }
    }
}
