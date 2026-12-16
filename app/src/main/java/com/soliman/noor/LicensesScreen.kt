package com.soliman.noor

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Every text, sound, font and library the app ships, with where it came from and what its licence
 * is. Kept in the app itself, not only on a web page, so a reader can check it offline.
 */
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ChevronRight, "رجوع") }
            Column {
                Text("التراخيص والمصادر", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = colors.onBackground)
                Text("كل نص وصوت وخط في التطبيق ومن فين جه", fontSize = 12.sp, color = colors.onSurfaceVariant)
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { SectionTitle("النصوص") }
            item {
                LicenseCard(
                    title = "القرآن الكريم",
                    body = "نص المصحف بالرسم العثماني ومواضع الآيات على صفحات المصحف، وصور صفحات مصحف المدينة من " +
                        "مشروع mushaf-madani-cdn على GitHub.",
                    links = listOf(
                        "صور المصحف" to "https://github.com/SakinaDevGroup/mushaf-madani-cdn",
                        "quran.com" to "https://quran.com"
                    ),
                    ctx = ctx
                )
            }
            item {
                LicenseCard(
                    title = "قصص الأنبياء للإمام ابن كثير",
                    body = "النص من ويكي مصدر، بترتيب أبواب الكتاب. النص المُستنسخ فقط تحت رخصة المشاع الإبداعي " +
                        "نسب المصنف — الترخيص بالمثل 4.0. حقوق الكتاب الأصلي لمؤلفه ولدار النشر.",
                    links = listOf(
                        "المصدر: ويكي مصدر" to SOURCE,
                        "نص الرخصة CC BY-SA 4.0" to LICENSE
                    ),
                    ctx = ctx
                )
            }
            item {
                LicenseCard(
                    title = "كتب المكتبة",
                    body = "أربعة كتب كلاسيكية، نصّها في الملك العام، وصفحاتها من إخراج التطبيق نفسه من نص ويكي مصدر: " +
                        "رياض الصالحين للنووي (ت ٦٧٦هـ)، والأربعون النووية للنووي، والداء والدواء لابن قيم الجوزية (ت ٧٥١هـ)، " +
                        "والسيرة النبوية لابن كثير (ت ٧٧٤هـ) من البداية والنهاية. النسخ النصية من ويكي مصدر تحت رخصة " +
                        "المشاع الإبداعي — نسب المصنف، الترخيص بالمثل 4.0، وكل كتاب أول صفحة فيه فيها مصدره وترخيصه.",
                    links = listOf(
                        "رياض الصالحين" to "https://ar.wikisource.org/wiki/%D8%B1%D9%8A%D8%A7%D8%B6_%D8%A7%D9%84%D8%B5%D8%A7%D9%84%D8%AD%D9%8A%D9%86",
                        "الأربعون النووية" to "https://ar.wikisource.org/wiki/%D8%A7%D9%84%D8%A3%D8%B1%D8%A8%D8%B9%D9%88%D9%86_%D8%A7%D9%84%D9%86%D9%88%D9%88%D9%8A%D8%A9",
                        "الداء والدواء" to "https://ar.wikisource.org/wiki/%D8%A7%D9%84%D8%AC%D9%88%D8%A7%D8%A8_%D8%A7%D9%84%D9%83%D8%A7%D9%81%D9%8A_%D9%84%D9%85%D9%86_%D8%B3%D8%A3%D9%84_%D8%B9%D9%86_%D8%A7%D9%84%D8%AF%D9%88%D8%A7%D8%A1_%D8%A7%D9%84%D8%B4%D8%A7%D9%81%D9%8A_1",
                        "السيرة النبوية" to "https://ar.wikisource.org/wiki/%D8%A7%D9%84%D8%A8%D8%AF%D8%A7%D9%8A%D8%A9_%D9%88%D8%A7%D9%84%D9%86%D9%87%D8%A7%D9%8A%D8%A9"
                    ),
                    ctx = ctx
                )
            }
            item {
                LicenseCard(
                    title = "الأذكار والأدعية",
                    body = "أذكار الصباح والمساء وأذكار اليوم مأخوذة من السنة، ومكتوبة داخل التطبيق.",
                    links = emptyList(),
                    ctx = ctx
                )
            }
            item { SectionTitle("الأصوات") }
            item {
                LicenseCard(
                    title = "تسجيلات الأذان",
                    body = "الست تسجيلات في التطبيق هي تسجيلات خاصة بصاحب التطبيق، وبتتضمن كما هي من غير تعديل. " +
                        "مفيش أي تسجيل من طرف تالت جوه التطبيق.",
                    links = emptyList(),
                    ctx = ctx
                )
            }
            item {
                LicenseCard(
                    title = "تسجيل «صلِّ على محمد»",
                    body = "الجملة اللي بيقولها تذكير الصلاة على النبي مسجّلة للتطبيق مخصوص، صوت واحد بالفصحى، " +
                        "ومحطوطة في التطبيق زي ما هي. مش تسجيل حد تاني ومش محتاجة نسب لأي جهة.",
                    links = emptyList(),
                    ctx = ctx
                )
            }
            item {
                LicenseCard(
                    title = "تلاوات القرآن",
                    body = "التلاوات مش متضمنة في التطبيق؛ بتتسمع من على النت من quran.com وquranicaudio.com " +
                        "وقرّاءها مذكورين بأسمائهم في قايمة القرّاء.",
                    links = listOf(
                        "quran.com" to "https://quran.com",
                        "quranicaudio.com" to "https://quranicaudio.com"
                    ),
                    ctx = ctx
                )
            }
            item { SectionTitle("الرسومات والأيقونات") }
            item {
                LicenseCard(
                    title = "أيقونات أوقات الصلاة وويدجت الصلاة القادمة",
                    body = "أيقونات الفجر والظهر والعصر والمغرب والعشاء، وويدجت «الصلاة القادمة»، مرسومة داخل " +
                        "التطبيق نفسه بالكود، مش مأخوذة من أي مكتبة أيقونات ولا محتاجة نسب لأي حد.",
                    links = emptyList(),
                    ctx = ctx
                )
            }
            item { SectionTitle("الخطوط") }
            item {
                LicenseCard(
                    title = "خط Amiri Quran وخط Cairo",
                    body = "الاتنين تحت رخصة SIL Open Font License 1.1، وبيتنشر بيهم نص الرخصة مع التطبيق.",
                    links = listOf("نص رخصة OFL" to "https://openfontlicense.org"),
                    ctx = ctx
                )
            }
            item { SectionTitle("المكتبات مفتوحة المصدر") }
            item {
                LicenseCard(
                    title = "Kotlin وKotlin Coroutines",
                    body = "Apache License 2.0.",
                    links = listOf("kotlinlang.org" to "https://kotlinlang.org"),
                    ctx = ctx
                )
            }
            item {
                LicenseCard(
                    title = "AndroidX وJetpack Compose وMaterial 3",
                    body = "Apache License 2.0.",
                    links = listOf("AndroidX" to "https://developer.android.com/jetpack/androidx"),
                    ctx = ctx
                )
            }
            item { SectionTitle("التصميم") }
            item {
                LicenseCard(
                    title = "التطبيق وأيقونته",
                    body = "من تطوير وتصميم محمد سليمان الفقي. التطبيق مجاني ولا يهدف للربح.",
                    links = emptyList(),
                    ctx = ctx
                )
            }
            item {
                // The same link as «عن التطبيق», so the policy is one tap from the licences too.
                TextButton(
                    onClick = { openExternal(ctx, "https://mohamed-solimann.github.io/noor-app/") },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("سياسة الخصوصية", fontSize = 13.sp) }
            }
            item {
                Spacer(Modifier.height(6.dp))
                Text(
                    "لو حسّيت إن أي حاجة هنا ناقصة أو مش صح، ابعتلنا من «ساهم معنا» في صفحة عن التطبيق.",
                    color = colors.onSurfaceVariant, fontSize = 11.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LicenseCard(title: String, body: String, links: List<Pair<String, String>>, ctx: Context) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(24.dp), color = colors.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(body, color = colors.onSurfaceVariant, fontSize = 12.sp, lineHeight = 21.sp)
            if (links.isNotEmpty()) {
                // Whole labels only: a plain Row splits a long Arabic label mid-word across lines,
                // which reads as a typo. FlowRow moves a label to the next line instead.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    links.forEach { (label, url) ->
                        TextButton(onClick = { openExternal(ctx, url) }) {
                            Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

private fun openExternal(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "مفيش تطبيق يفتح اللينك ده", Toast.LENGTH_SHORT).show()
    }
}
