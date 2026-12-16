package com.soliman.noor

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The public policy page. Play wants it reachable from inside the app, not only from the listing. */
private const val POLICY_URL = "https://mohamed-solimann.github.io/noor-app/"

private const val CONTRIBUTE_MAIL = "mohamed.solimann01@gmail.com"
private const val CONTRIBUTE_SUBJECT = "مسيرة - مساهمة"

/** The version the phone actually has, so this screen never drifts from the build. */
private fun installedVersion(ctx: Context): Pair<String, Long> {
    val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    val name = info.versionName ?: ""
    val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    return name to code
}

/** The message he gets: addressed to him, subject filled in, nothing written or sent by the app. */
internal fun contributeIntent(): Intent = Intent(
    Intent.ACTION_SENDTO,
    Uri.parse("mailto:" + Uri.encode(CONTRIBUTE_MAIL) + "?subject=" + Uri.encode(CONTRIBUTE_SUBJECT))
)

/** Opens a mail app with the message already addressed. Nothing is sent from here. */
private fun writeToUs(ctx: Context) {
    try {
        ctx.startActivity(contributeIntent())
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "مفيش تطبيق بريد على الجهاز", Toast.LENGTH_LONG).show()
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val (versionName, versionCode) = remember { installedVersion(ctx) }
    val appName = remember { ctx.packageManager.getApplicationLabel(ctx.applicationInfo).toString() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ChevronRight, "رجوع") }
            Column {
                Text("عن التطبيق", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = colors.onBackground)
                Text("الإصدار والترخيص والتواصل", fontSize = 12.sp, color = colors.onSurfaceVariant)
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(shape = RoundedCornerShape(26.dp), color = colors.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(appName, color = colors.onPrimaryContainer, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "الإصدار $versionName (${arabicNum(versionCode.toInt())})",
                            color = colors.onPrimaryContainer.copy(alpha = 0.85f), fontSize = 14.sp
                        )
                    }
                }
            }
            item {
                AboutCard(icon = { Icon(Icons.Rounded.Favorite, null, tint = colors.primary) }) {
                    Text("من تطوير وتصميم", color = colors.onSurfaceVariant, fontSize = 12.sp)
                    Text("محمد سليمان الفقي", color = colors.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
            item {
                AboutCard(icon = { Icon(Icons.Rounded.Info, null, tint = colors.primary) }) {
                    Text("التطبيق مجاني ولا يهدف للربح", color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "جميع الكتب والملفات الموجودة حقوق الطبع والنشر تعود إلى مؤلفيها ودور النشر.",
                        color = colors.onSurfaceVariant, fontSize = 13.sp, lineHeight = 22.sp
                    )
                }
            }
            item {
                AboutCard(icon = { Icon(Icons.Rounded.Info, null, tint = colors.primary) }) {
                    Text("نص قصص الأنبياء", color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(CREDIT, color = colors.onSurfaceVariant, fontSize = 12.sp, lineHeight = 21.sp)
                    Row {
                        TextButton(onClick = { openUrl(ctx, SOURCE) }) { Text("المصدر: ويكي مصدر") }
                        TextButton(onClick = { openUrl(ctx, LICENSE) }) { Text("نص الرخصة CC BY-SA 4.0") }
                    }
                }
            }
            item {
                AboutCard(icon = { Icon(Icons.Rounded.PrivacyTip, null, tint = colors.primary) }) {
                    Text("سياسة الخصوصية", color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "الصفحة اللي بتشرح أي بيانات يتعامل معها التطبيق، وأين تذهب. بتتفتح في المتصفح.",
                        color = colors.onSurfaceVariant, fontSize = 13.sp, lineHeight = 22.sp
                    )
                    Row {
                        TextButton(onClick = { openUrl(ctx, POLICY_URL) }) { Text("افتح سياسة الخصوصية") }
                    }
                }
            }
            item {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { writeToUs(ctx) },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Icon(Icons.Rounded.MailOutline, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ساهم معنا", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "هيفتح تطبيق البريد وانت اللي تبعت الرسالة.",
                    color = colors.onSurfaceVariant, fontSize = 11.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun AboutCard(icon: @Composable () -> Unit, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(24.dp), color = colors.surface, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp)) {
            icon()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
        }
    }
}

private fun openUrl(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "مفيش تطبيق يفتح اللينك ده", Toast.LENGTH_SHORT).show()
    }
}
