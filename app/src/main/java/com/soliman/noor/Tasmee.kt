package com.soliman.noor

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * التسميع: he recites, the app follows him word by word.
 *
 * Three pieces, kept apart on purpose:
 *  - [WordAligner] turns "what was heard" into a state per word of the ayah. Pure logic, no Android.
 *  - [SpeechSource] supplies what was heard; [AndroidSpeechSource] is the platform recognizer.
 *  - [TasmeeScreen] only knows those two interfaces, so a better recognizer or a better alignment
 *    can replace either one without the screen being rewritten.
 */

/** Where one word of the ayah stands right now. */
enum class WordState { HIDDEN, CORRECT, WRONG }

/** The one thing the screen needs from an alignment: a state per word, in order. */
interface WordAligner {
    fun states(expected: List<String>, heard: List<String>): List<WordState>
}

/** The one thing the screen needs from a recognizer: words, and a way to stop it. */
interface SpeechSource {
    /** The words heard in the current stretch of speech; [final] when the engine has settled them. */
    var onHeard: ((text: String, final: Boolean) -> Unit)?
    var onError: ((message: String) -> Unit)?
    fun start()
    fun stop()
    fun release()
}

/**
 * Arabic as the ear and the page disagree about it: the recognizer returns the words of the Quran
 * without the diacritics it cannot hear, spells a madd with or without its alef, and picks one of
 * the hamza seats. All of that is the same word to a listener, so it is the same word here.
 */
object TasmeeText {
    // Diacritics, the small Quranic marks, and the tatweel used to stretch a line.
    private val marks = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val noise = Regex("[^\\p{IsArabic}\\p{L}]")

    fun normalize(word: String): String {
        val plain = marks.replace(word, "")
        val sb = StringBuilder(plain.length)
        for (ch in plain) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> sb.append('ا')
                'ى', 'ئ' -> sb.append('ي')
                'ؤ' -> sb.append('و')
                'ة' -> sb.append('ه')
                // A lone hamza is not a letter anyone hears between two words.
                'ء' -> {}
                else -> sb.append(ch)
            }
        }
        return noise.replace(sb.toString(), "")
    }

    /** The words of a text, normalized, ready to be compared with what was heard. */
    fun words(text: String): List<String> =
        text.split(Regex("\\s+")).map { normalize(it) }.filter { it.isNotEmpty() }

    /** The words as printed, so the page keeps its own spelling and diacritics. */
    fun displayWords(text: String): List<String> =
        text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    /**
     * The same word heard a little differently: a madd written with its alef or without it, a
     * hamza seat that moved, one letter the recognizer dropped. A different word is not similar,
     * which is what keeps a real mistake a mistake.
     */
    fun similar(a: String, b: String): Boolean {
        if (a == b) return true
        if (a.isEmpty() || b.isEmpty()) return false
        val d = distance(a, b)
        val longest = maxOf(a.length, b.length)
        if (1.0 - d.toDouble() / longest >= 0.75) return true
        if (d <= 1 && longest >= 4) return true
        return d <= 2 && longest >= 9
    }

    /** Plain Levenshtein distance over two short words. */
    fun distance(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }
}

/**
 * Aligns the ayah's words with the words heard, by dynamic programming, so one mis-heard word
 * does not shift every word after it: the two sequences are matched in order, a heard word counts
 * for an expected word only when the two are [TasmeeText.similar], and words the reciter has not
 * reached yet stay hidden rather than being called mistakes.
 */
object LevenshteinAligner : WordAligner {
    private const val MATCH = 0.0
    private const val GAP = 1.0

    override fun states(expected: List<String>, heard: List<String>): List<WordState> {
        val e = expected.map { TasmeeText.normalize(it) }
        val h = heard.map { TasmeeText.normalize(it) }.filter { it.isNotEmpty() }
        val n = e.size
        val m = h.size
        if (n == 0) return emptyList()
        if (m == 0) return List(n) { WordState.HIDDEN }

        val cost = Array(n + 1) { DoubleArray(m + 1) }
        for (i in 1..n) cost[i][0] = i * GAP
        for (j in 1..m) cost[0][j] = j * GAP
        for (i in 1..n) {
            for (j in 1..m) {
                val sub = if (TasmeeText.similar(e[i - 1], h[j - 1])) MATCH else 1.0
                cost[i][j] = minOf(
                    cost[i - 1][j - 1] + sub,
                    cost[i - 1][j] + GAP,
                    cost[i][j - 1] + GAP
                )
            }
        }

        val matched = BooleanArray(n)
        val good = BooleanArray(n)
        var i = n
        var j = m
        while (i > 0 && j > 0) {
            val sub = if (TasmeeText.similar(e[i - 1], h[j - 1])) MATCH else 1.0
            when (cost[i][j]) {
                cost[i - 1][j - 1] + sub -> {
                    matched[i - 1] = true
                    good[i - 1] = sub == MATCH
                    i--
                    j--
                }
                cost[i - 1][j] + GAP -> i--
                else -> j--
            }
        }

        // The furthest word that was actually said right: everything after it has simply not been
        // reached yet, so it stays hidden instead of turning red.
        var lastGood = -1
        for (k in 0 until n) if (matched[k] && good[k]) lastGood = k

        return List(n) { k ->
            when {
                matched[k] && good[k] -> WordState.CORRECT
                k > lastGood && !matched[k] -> WordState.HIDDEN
                else -> WordState.WRONG
            }
        }
    }
}

/**
 * The platform recognizer, in Arabic, preferring the on-device model so reciting works without a
 * connection. The engine closes the session after a pause, so it is restarted for as long as the
 * screen is listening: he can stop between ayat without touching the button.
 */
class AndroidSpeechSource(private val ctx: Context) : SpeechSource, RecognitionListener {

    override var onHeard: ((text: String, final: Boolean) -> Unit)? = null
    override var onError: ((message: String) -> Unit)? = null

    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var available = true

    /** True when the phone can recognize speech at all; the screen says so when it cannot. */
    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(ctx)

    /** True when the words are recognized on the phone, with no audio leaving it. */
    fun isOnDevice(): Boolean =
        android.os.Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)

    private fun ensure(): SpeechRecognizer? {
        val existing = recognizer
        if (existing != null) return existing
        if (!isAvailable()) {
            available = false
            return null
        }
        return try {
            SpeechRecognizer.createSpeechRecognizer(ctx).also {
                it.setRecognitionListener(this)
                recognizer = it
            }
        } catch (_: Exception) {
            available = false
            null
        }
    }

    override fun start() {
        val r = ensure()
        if (r == null) {
            onError?.invoke("التعرّف على الكلام مش متاح على الموبايل ده")
            return
        }
        listening = true
        listen(r)
    }

    private fun listen(r: SpeechRecognizer) {
        if (!listening) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
        }
        try {
            r.cancel()
            r.startListening(intent)
        } catch (_: Exception) {
            onError?.invoke("مش قادر أبدأ السماع، جرّب تاني")
        }
    }

    override fun stop() {
        listening = false
        main.removeCallbacksAndMessages(null)
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
        }
    }

    override fun release() {
        listening = false
        main.removeCallbacksAndMessages(null)
        try {
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }

    private fun emit(results: Bundle?, final: Boolean) {
        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull().orEmpty()
        if (text.isNotBlank()) onHeard?.invoke(text, final)
    }

    private fun again() {
        if (!listening) return
        val r = recognizer ?: return
        main.removeCallbacksAndMessages(null)
        main.postDelayed({ if (listening) listen(r) }, 250L)
    }

    override fun onResults(results: Bundle?) {
        emit(results, true)
        again()
    }

    override fun onPartialResults(results: Bundle?) = emit(results, false)

    override fun onError(error: Int) {
        when (error) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                onError?.invoke("التطبيق محتاج إذن الميكروفون عشان يسمعك")
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> again()
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                onError?.invoke("التعرّف على العربي مش متاح على الموبايل ده")
            else -> again()
        }
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    /** Whether the phone had a recognizer at all, for the screen's own message. */
    fun hadRecognizer(): Boolean = available
}
