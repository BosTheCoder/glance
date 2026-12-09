package io.github.bosthecoder.glance

import android.app.Activity
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.Button
import android.widget.LinearLayout
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlin.concurrent.thread

/**
 * An alarm another app raised (docs/android.md, "Alarms from other apps"). [level]: needs, urgent or critical.
 * The companion is pure (no Android), so AlarmTest runs on the JVM. Windows' Alarm record must match it.
 */
data class Alarm(val id: String, val level: String, val title: String, val body: String, val open: String, val from: String = "",
                 val buttons: List<String> = emptyList(), val dismiss: String = "", val replaces: String = "") {
    companion object {
        private val LEVELS = listOf("needs", "urgent", "critical")

        /** Only a tailnet URL: anyone can post to an ntfy topic, but only Kelvin's tailnet can serve the alarm behind it. */
        fun trusted(url: String) = runCatching { URI(url.trim()) }.getOrNull()
            ?.let { it.scheme == "https" && it.host?.lowercase()?.endsWith(".ts.net") == true } ?: false

        /** The fetched JSON, or null if it isn't a well-formed alarm. [open] is kept only if it's https. */
        fun parse(json: String): Alarm? = runCatching {
            JSONObject(json).run {
                val open = optString("open")
                Alarm(optString("id"), optString("level"), optString("title"), optString("body"), if (open.startsWith("https://")) open else "",
                    optString("from").take(24),
                    optJSONArray("buttons")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() && it.length <= 40 }.take(3) } ?: emptyList(),
                    optString("dismiss").take(40), optString("replaces"))
            }
        }.getOrNull()?.takeIf { it.id.isNotEmpty() && it.level in LEVELS }

        /**
         * Which app a link opens in: the installed Chrome web app (WebAPK, start URL per package) whose start URL [url]
         * begins with, longest first (several web apps share the tailnet host); else any web app that takes it; else Chrome;
         * null leaves it to the default browser, which on his phone is Edge.
         */
        fun opener(url: String, webApks: Map<String, String>, chrome: Boolean): String? =
            webApks.filterValues { it.isNotEmpty() && url.startsWith(it) }.maxByOrNull { it.value.length }?.key
                ?: webApks.keys.firstOrNull() ?: if (chrome) CHROME else null

        const val CHROME = "com.android.chrome"

        // A UK number (020 3808 9016, 07700 900123, +44 20 3808 9016), the same rule as the Concierge app's markdown.js.
        private val PHONE = Regex("""(?<![\w+/.:=-])((?:\+44 ?(?:\(0\) ?)?|0)\d{2,4}(?:[ -]?\d{3,4}){1,2})(?![\w-])""")

        /** The first UK phone number in [text], as written and as a tel: number to dial, or null. */
        fun phone(text: String): Pair<String, String>? = PHONE.findAll(text).firstNotNullOfOrNull { m ->
            val n = m.value.filter(Char::isDigit).replaceFirst(Regex("^440"), "44")
            if (Regex("^(0\\d{9,10}|44\\d{9,10})$").matches(n)) m.value to (if (n[0] == '0') n else "+$n") else null
        }

        /** [seen] plus [id], keeping the last [keep]; null if it was already there: it has fired before. */
        fun remember(seen: List<String>, id: String, keep: Int = 100): List<String>? = if (id in seen) null else (seen + id).takeLast(keep)
    }
}

/**
 * Listens, always (from the widget's service), to the alarm topic of each account, plus the sync topic for "alarm:<id>"
 * answers from Windows. An alarm message is only a URL: fetched from the tailnet, and only a 200 with a well-formed
 * alarm fires, so a fake one can't.
 */
object Alarms {
    private const val VIOLET = 0xFF8B5CF6.toInt()
    private val main = Handler(Looper.getMainLooper())

    /** Opens [url] in the Concierge web app rather than the default browser ([Alarm.opener]). */
    fun view(ctx: Context, url: String): Intent {
        val i = Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pm = ctx.packageManager
        val handlers = runCatching { pm.queryIntentActivities(i, PackageManager.MATCH_ALL).map { it.activityInfo.packageName } }.getOrDefault(emptyList())
        val webApks = handlers.filter { it.startsWith("org.chromium.webapk.") }.associateWith { p ->
            runCatching { pm.getApplicationInfo(p, PackageManager.GET_META_DATA).metaData?.getString("org.chromium.webapk.shell_apk.startUrl") }.getOrNull().orEmpty()
        }
        Alarm.opener(url, webApks, Alarm.CHROME in handlers)?.let(i::setPackage)
        Log.i("Glance", "alarm link $url -> ${i.`package` ?: "default"} (web apps: $webApks)")
        return i
    }

    fun listen(ctx: Context): () -> Unit {
        var alarmTopics = emptySet<String>()   // listener thread only
        return Relay.listen({
            val accounts = Relay.accounts(ctx)
            alarmTopics = accounts.map(Sync::alarmTopic).toSet()
            alarmTopics.toList() + accounts.map(Sync::topic)
        }) { topic, msg, _ ->
            if (topic in alarmTopics) arrived(ctx, msg)
            else if (msg.startsWith("alarm:")) main.post { AlarmScreen.answered(ctx, msg.removePrefix("alarm:")) }
        }
    }

    /** On the listener thread. */
    private fun arrived(ctx: Context, url: String) {
        if (!Alarm.trusted(url)) { Log.w("Glance", "alarm ignored, not a tailnet https URL: $url"); return }
        val a = runCatching {
            (URL(url.trim()).openConnection() as HttpURLConnection).run {
                connectTimeout = 10_000; readTimeout = 10_000; instanceFollowRedirects = false
                try { if (responseCode == 200) Alarm.parse(inputStream.bufferedReader().readText()) else null } finally { disconnect() }
            }
        }.onFailure { Log.w("Glance", "alarm fetch failed: $url", it) }.getOrNull() ?: return
        val prefs = Prefs(ctx)
        prefs.alarmsSeen = Alarm.remember(prefs.alarmsSeen, a.id) ?: return
        main.post { fire(ctx, a, url.trim()) }
    }

    /** Presses one of its [Alarm.buttons]: posted back to the URL the alarm came from. Null if it went through, else what to tell them. Blocks. */
    fun press(url: String, button: String): String? = runCatching {
        (URL(url).openConnection() as HttpURLConnection).run {
            connectTimeout = 10_000; readTimeout = 10_000; instanceFollowRedirects = false
            requestMethod = "POST"; doOutput = true; setRequestProperty("Content-Type", "application/json")
            try {
                outputStream.use { it.write(JSONObject().put("button", button).toString().toByteArray()) }
                if (responseCode in 200..299) null
                else "Not sent: " + (runCatching { JSONObject(errorStream.bufferedReader().readText()).getString("error") }.getOrNull() ?: "error $responseCode")
            } finally { disconnect() }
        }
    }.getOrElse { Log.w("Glance", "alarm button failed: $url", it); "Not sent: no connection. Try again." }

    private fun fire(ctx: Context, a: Alarm, url: String) {
        if (a.level != "critical" && System.currentTimeMillis() < Prefs(ctx).pausedUntil) return   // Pause never mutes critical
        channels(ctx)
        val n = NotificationCompat.Builder(ctx, a.level)
            // Its own icon and violet, plus who sent it in the header, so it never looks like a calendar alert.
            .setSmallIcon(R.drawable.ic_alarm).setColor(VIOLET).setSubText(a.from.ifEmpty { null }).setLargeIcon(badge(ctx))
            .setContentTitle(a.title).setContentText(a.body).setStyle(NotificationCompat.BigTextStyle().bigText(a.body))
            .setAutoCancel(true)
        Alarm.phone("${a.title}\n${a.body}")?.let { (shown, tel) -> n.addAction(0, "Call $shown", PendingIntent.getActivity(ctx, a.id.hashCode() + 1,
            Intent(Intent.ACTION_DIAL, "tel:$tel".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)) }
        if (a.open.isNotEmpty()) n.setContentIntent(PendingIntent.getActivity(ctx, a.id.hashCode(),
            view(ctx, a.open), PendingIntent.FLAG_IMMUTABLE))
        if (a.level != "needs") {
            // The page turns the screen on over the lock screen, as Windows shows it. Critical also rings like an alarm clock
            // until it's answered; urgent sounds through its channel instead.
            val i = AlarmScreen.intent(ctx, a, url)
            val page = PendingIntent.getActivity(ctx, a.id.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            n.setCategory(NotificationCompat.CATEGORY_ALARM).setFullScreenIntent(page, true)
            if (a.level == "critical") n.setOngoing(true).setContentIntent(page)
            AlarmScreen.enqueue(ctx, i)
            if (ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false) runCatching { ctx.startActivity(i) }
        }
        // Urgent keeps sounding (the channel's sound and buzz, through Do Not Disturb) until it's tapped or swiped away.
        val built = n.build().apply { if (a.level == "urgent") flags = flags or Notification.FLAG_INSISTENT }
        try { NotificationManagerCompat.from(ctx).notify("alarm", a.id.hashCode(), built) } catch (_: SecurityException) {}
    }

    /** A violet disc with the chat bubble. Samsung's shade shows this in place of the app icon (and ignores the small icon and tint). */
    private fun badge(ctx: Context): Bitmap {
        val px = 192
        return Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            c.drawCircle(px / 2f, px / 2f, px / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = VIOLET })
            ctx.getDrawable(R.drawable.ic_alarm)!!.apply { setBounds(px / 4, px / 4, px * 3 / 4, px * 3 / 4); draw(c) }
        }
    }

    /**
     * One channel per level. Created on every alarm, because Android only applies bypass-Do-Not-Disturb to an existing
     * channel once Glance has notification-policy access (the setup screen's Grant).
     */
    private fun channels(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
        NotificationChannel("needs", "Alarms: needs you", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Another app needs you, when you get a moment"
        },
        NotificationChannel("urgent", "Alarms: urgent", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Fills the screen and keeps sounding, through Do Not Disturb, until you answer it"
            setBypassDnd(true); enableVibration(true)
            setSound(Settings.System.DEFAULT_NOTIFICATION_URI, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).build())
        },
        NotificationChannel("critical", "Alarms: critical", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Fills the screen and sounds like an alarm clock until you answer it"
            setBypassDnd(true); setSound(null, null); enableVibration(false)   // the page sounds and buzzes itself
        },
    ))
}

/**
 * The full-screen page for an urgent (amber) or critical (red) alarm: title, body, Open and Dismiss, and the
 * alarm's own buttons if it has any. Over the lock screen
 * with the screen on (manifest). A critical one also rings and buzzes like an alarm clock until one is pressed. Back does
 * nothing. Several queue up.
 * Answering tells Windows ("alarm:<id>" on the sync topic), and an answer from Windows closes it here.
 */
class AlarmScreen : Activity() {
    companion object {
        fun intent(ctx: Context, a: Alarm, url: String) = Intent(ctx, AlarmScreen::class.java)
            .putExtra("id", a.id).putExtra("level", a.level).putExtra("title", a.title).putExtra("body", a.body).putExtra("open", a.open).putExtra("from", a.from)
            .putExtra("buttons", a.buttons.toTypedArray()).putExtra("dismiss", a.dismiss).putExtra("replaces", a.replaces).putExtra("url", url)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Main thread only. */
        private val queue = ArrayList<Intent>()
        private var live: AlarmScreen? = null
        private val done = HashSet<String>()   // answered: a full-screen intent arriving late mustn't bring it back
        private fun Intent.id() = getStringExtra("id") ?: ""

        fun enqueue(ctx: Context, i: Intent) {
            if (i.id() !in done && queue.none { it.id() == i.id() }) {
                // The same thing ringing again takes its earlier page's place, so a reminder left alone doesn't pile up.
                val key = i.getStringExtra("replaces") ?: ""
                if (key.isNotEmpty()) queue.filter { it.getStringExtra("replaces") == key }.forEach {
                    queue -= it; done += it.id(); NotificationManagerCompat.from(ctx).cancel("alarm", it.id().hashCode())
                }
                queue += i
            }
            live?.apply { ring(); show() }
        }

        /** Answered here or on Windows: its page and notification go. */
        fun answered(ctx: Context, id: String) {
            done += id
            NotificationManagerCompat.from(ctx).cancel("alarm", id.hashCode())
            if (queue.removeAll { it.id() == id }) live?.apply { ring(); show() }
        }
    }

    private var ringtone: Ringtone? = null
    private var ringing = false
    private val vibrator by lazy {
        if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        live = this; enqueue(this, intent); show()
    }

    /** Ring while a critical one is queued (an urgent page that's up starts ringing if one arrives behind it). */
    private fun ring() {
        val critical = queue.any { it.getStringExtra("level") == "critical" }
        if (!critical && ringing) stopRinging()
        if (!critical || ringing) return
        ringing = true
        // Alarm usage: what an alarm clock uses, so it sounds in silent mode and through Do Not Disturb.
        ringtone = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))?.apply {
            audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            if (Build.VERSION.SDK_INT >= 28) isLooping = true
            play()
        }
        val buzz = VibrationEffect.createWaveform(longArrayOf(0, 800, 400), 0)
        if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(buzz, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        else @Suppress("DEPRECATION") vibrator.vibrate(buzz, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }
    override fun onStart() { super.onStart(); OverlayService.hide(true) }
    override fun onStop() { OverlayService.hide(false); super.onStop() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); enqueue(this, intent) }
    private fun stopRinging() { ringtone?.stop(); ringtone = null; vibrator.cancel(); ringing = false }
    override fun onDestroy() { if (ringing) stopRinging(); if (live === this) live = null; super.onDestroy() }
    @Deprecated("Back does nothing: only Open or Dismiss stops the alarm") override fun onBackPressed() {}

    private fun show(error: String = "") {
        val i = queue.firstOrNull() ?: return finish()
        val open = i.getStringExtra("open") ?: ""
        val critical = i.getStringExtra("level") == "critical"
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(if (critical) 0xFF7A0E14.toInt() else 0xFF0E0E10.toInt()); setPadding(dp(28), dp(48), dp(28), dp(48))
            addView(text((if (critical) "⏰  ALARM" else "⚠  URGENT") +
                (i.getStringExtra("from")?.takeIf { it.isNotEmpty() }?.let { "  ·  ${it.uppercase()}" } ?: "") + if (queue.size > 1) "  ·  1 OF ${queue.size}" else "", 16f,
                if (critical) 0xFFFF8A8A.toInt() else AMBER, bold = true).apply { letterSpacing = 0.1f })
            addView(text(i.getStringExtra("title") ?: "", 40f, Color.WHITE, bold = true).apply { maxLines = 4; setPadding(0, dp(12), 0, dp(8)) })
            addView(text(i.getStringExtra("body") ?: "", 20f, 0xCCFFFFFF.toInt()).apply { maxLines = if (i.hasExtra("buttons") && i.getStringArrayExtra("buttons")!!.isNotEmpty()) 5 else 8; setPadding(0, 0, 0, dp(36)) })
            if (error.isNotEmpty()) addView(text(error, 18f, 0xFFFF8A8A.toInt(), bold = true))
            val buttons = i.getStringArrayExtra("buttons") ?: emptyArray()
            val strong = if (critical) 0xFFD02B35.toInt() else 0xFF9A6310.toInt()
            fun own(label: String, bg: Int, height: Int) = addView(button(label, bg, height) { press(this, i, label) })
            fun openButton(bg: Int, height: Int) { if (open.isNotEmpty()) addView(button("Open", bg, height) {
                runCatching { startActivity(Alarms.view(this@AlarmScreen, open)) }
                answer(i.id())
            }) }
            fun dismiss() = addView(button(i.getStringExtra("dismiss").orEmpty().ifEmpty { "Dismiss" }, 0x33FFFFFF, 60) { answer(i.id()) })
            Alarm.phone("${i.getStringExtra("title")}\n${i.getStringExtra("body")}")?.let { (shown, tel) -> addView(button("📞  Call $shown", 0xFF1E8E3E.toInt(), 72) {
                runCatching { startActivity(Intent(Intent.ACTION_DIAL, "tel:$tel".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) }
            if (buttons.isEmpty()) { openButton(strong, 72); dismiss() }
            else { own(buttons[0], strong, 72); dismiss(); buttons.drop(1).forEach { own(it, 0x33FFFFFF, 60) }; openButton(0x33FFFFFF, 60) }
        })
    }

    /** One of the alarm's own buttons. The page stays up until the app that raised it has the answer. */
    private fun press(page: LinearLayout, i: Intent, label: String) {
        (0 until page.childCount).map(page::getChildAt).filterIsInstance<Button>().forEach { it.isEnabled = false; if (it.text == label) it.text = "Sending…" }
        thread {
            val error = Alarms.press(i.getStringExtra("url") ?: "", label)
            runOnUiThread { if (error == null) answer(i.id()) else show(error) }
        }
    }

    private fun answer(id: String) { Relay.send(applicationContext, "alarm:$id"); answered(this, id) }

    private fun button(s: String, bg: Int, height: Int, onClick: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; setTextColor(Color.WHITE); textSize = if (height > 60) 22f else 18f
        background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(bg) }
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(height)).apply { topMargin = dp(12) }
        setOnClickListener { onClick() }
    }
}
