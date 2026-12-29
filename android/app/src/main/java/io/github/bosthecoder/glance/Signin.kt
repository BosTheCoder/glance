package io.github.bosthecoder.glance

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.util.Log
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewStructure
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import android.view.autofill.AutofillManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import org.json.JSONObject
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import kotlin.concurrent.thread

/**
 * A site another app wants you to sign in to (docs/android.md, "Sign-in screen"). The companion is pure, so SigninTest
 * runs on the JVM.
 */
data class Signin(val site: String, val code: Boolean, val text: String, val problem: String, val also: String = "") {
    companion object {
        /** The https URL behind a glance-signin: link, or null unless it's a sign-in card on a tailnet host. */
        fun url(link: String): String? = link.takeIf { it.startsWith("glance-signin://") }?.replaceFirst("glance-signin", "https")
            ?.takeIf { u -> Alarm.trusted(u) && URI(u).run { userInfo == null && path.endsWith("/signin") && Regex("msg=\\d+").matches(query ?: "") } }

        fun msg(url: String) = url.substringAfterLast("msg=").toLong()
        fun next(url: String, msg: Long) = url.substringBeforeLast("msg=") + "msg=$msg"

        /**
         * A Tailscale address. *.ts.net alone isn't enough here: anyone can put a public page on one (Funnel), and a link to
         * it could then ask for a real site's password. Public names resolve to public addresses, his own machines to these.
         */
        fun tailnet(a: InetAddress): Boolean = a.address.map { it.toInt() and 0xFF }.let { b ->
            if (a is Inet4Address) b[0] == 100 && b[1] in 64..127
            else b.take(6) == listOf(0xfd, 0x7a, 0x11, 0x5c, 0xa1, 0xe0)
        }

        fun parse(json: String): Signin? = runCatching {
            JSONObject(json).run {
                val site = getString("site")
                val hosts = optJSONArray("hosts")?.let { h -> List(h.length()) { h.getString(it) } }.orEmpty()
                Signin(site, getString("step") == "code", optString("text"), optString("problem"), (hosts - site).joinToString(", "))
            }
        }.getOrNull()?.takeIf { Regex("[A-Za-z0-9.-]+").matches(it.site) }
    }
}

/**
 * The boxes for one sign-in card. They tell Android they belong to the card's site ([SiteField]), so Bitwarden offers that
 * site's login, which it can't do on the Concierge web page. What's typed goes to the card's server only, and is never
 * stored or logged.
 */
class SigninScreen : Activity() {
    private var url = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(FLAG_SECURE, FLAG_SECURE)   // no screenshots or screen sharing of what's typed
        open(intent)
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); open(intent) }

    private fun open(i: Intent) {
        url = Signin.url(i.dataString ?: "") ?: return finish()
        load()
    }

    private fun load() {
        val at = url
        page { note("Opening…") }
        background(at, { call(at, null) }) { r ->
            val s = r.getOrNull()?.let(Signin::parse)
            if (s != null) form(s) else page {
                note(r.exceptionOrNull()?.message ?: "That isn't a sign-in card.", bad = true)
                addView(button("Try again") { load() })
            }
        }
    }

    private fun form(s: Signin) = page {
        addView(text("🔒 ${s.site}", 26f, Color.WHITE, bold = true).apply { maxLines = 3; setPadding(0, 0, 0, dp(8)) })
        if (s.also.isNotEmpty()) note("Also goes to ${s.also}")
        if (s.text.isNotEmpty()) note(s.text)
        if (s.problem.isNotEmpty()) note(s.problem, bad = true)
        val name = if (s.code) null else field(s.site, "Username or email", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, View.AUTOFILL_HINT_USERNAME)
        val secret = if (s.code) field(s.site, "Code", InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, "smsOTPCode")
            else field(s.site, "Password", InputType.TYPE_TEXT_VARIATION_PASSWORD, View.AUTOFILL_HINT_PASSWORD)
        fun send() {
            val typed = JSONObject()
            if (name != null) typed.put("username", name.text.toString()).put("password", secret.text.toString())
            else typed.put("code", secret.text.toString())
            if (typed.keys().asSequence().any { typed.getString(it).isBlank() }) return toast(if (s.code) "Type the code" else "Type your username and password")
            submit(s, typed)
        }
        secret.imeOptions = EditorInfo.IME_ACTION_GO
        secret.setOnEditorActionListener { _, _, _ -> send(); true }
        addView(button("Sign in") { send() })
        note("Goes straight to ${s.site}. Claude never sees it, and it isn't saved.")
        (name ?: secret).requestFocus()
    }

    private fun submit(s: Signin, typed: JSONObject) {
        getSystemService(AutofillManager::class.java)?.cancel()   // or it offers to save the code as the site's password
        val at = url
        val body = JSONObject().put("msg", Signin.msg(at)).put("typed", typed).toString()
        page { addView(text("🔒 ${s.site}", 26f, Color.WHITE, bold = true).apply { maxLines = 3 }); note("Signing in… this can take a minute.") }
        background(at, { JSONObject(call(at, body)) }) { r ->
            val j = r.getOrNull()
            val next = j?.optLong("next") ?: 0
            when {
                j == null -> form(s.copy(problem = r.exceptionOrNull()?.message ?: "Something went wrong. Try again."))
                j.optBoolean("done") -> { toast("Signed in"); finish() }
                next > 0 -> { url = Signin.next(at, next); load() }
                else -> form(s.copy(problem = j.optString("problem").ifEmpty { "Not signed in. Try again." }))
            }
        }
    }

    /** [work] off the main thread, then [then] on it, unless the screen has moved to another card or gone. */
    private fun <T> background(at: String, work: () -> T, then: (Result<T>) -> Unit) = thread {
        val r = runCatching(work)
        runOnUiThread { if (!isDestroyed && url == at) then(r) }
    }

    /** GET, or POST [body]. Throws with words to show. Never logs the body. */
    private fun call(url: String, body: String?, again: Boolean = true): String {
        try {
            if (!InetAddress.getAllByName(URL(url).host).all(Signin::tailnet)) throw Told("That link isn't one of your own machines, so nothing was sent.")
            return (URL(url).openConnection() as HttpURLConnection).run {
                connectTimeout = 10_000; readTimeout = if (body == null) 10_000 else 180_000; instanceFollowRedirects = false
                if (body != null) { requestMethod = "POST"; doOutput = true; setRequestProperty("Content-Type", "application/json") }
                try {
                    if (body != null) outputStream.use { it.write(body.toByteArray()) }
                    if (responseCode == 200) inputStream.bufferedReader().readText()
                    else throw Told(runCatching { JSONObject(errorStream.bufferedReader().readText()).getString("error") }.getOrNull() ?: "Concierge answered $responseCode.")
                } finally { disconnect() }
            }
        } catch (e: Told) { throw e } catch (e: Exception) {
            Log.w("Glance", "sign-in call failed: ${e.javaClass.simpleName}")
            // Never connected, so nothing was sent: Tailscale or the network is often still waking up
            if (again && (e is ConnectException || e is UnknownHostException)) { Thread.sleep(1500); return call(url, body, false) }
            throw Told(if (body == null) "Can't reach Concierge. Is Tailscale on?" else "Lost the connection. Check the card in Concierge before trying again.")
        }
    }
    private class Told(m: String) : Exception(m)

    private fun page(fill: LinearLayout.() -> Unit) = setContentView(ScrollView(this).apply {
        setBackgroundColor(0xFF0E0E10.toInt()); fitsSystemWindows = true
        addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(32), dp(24), dp(32)); fill() })
    })

    private fun LinearLayout.note(s: String, bad: Boolean = false) =
        addView(text(s, 15f, if (bad) 0xFFFF8A8A.toInt() else 0xB3FFFFFF.toInt()).apply { maxLines = 12; setPadding(0, dp(8), 0, dp(8)) })

    private fun LinearLayout.field(site: String, label: String, type: Int, autofill: String): EditText {
        val f = SiteField(context, site).apply {
            id = View.generateViewId(); hint = label; inputType = InputType.TYPE_CLASS_TEXT or type
            setAutofillHints(autofill); importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
            setTextColor(Color.WHITE); setHintTextColor(0x80FFFFFF.toInt()); textSize = 18f; setPadding(dp(16), 0, dp(16), 0)
            background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(CARD); setStroke(dp(1), RIM) }
        }
        addView(f, LinearLayout.LayoutParams(MATCH_PARENT, dp(56)).apply { topMargin = dp(12) })
        return f
    }

    private fun button(s: String, onClick: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; setTextColor(Color.WHITE); textSize = 18f
        background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(0xFF2F4A86.toInt()) }
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(60)).apply { topMargin = dp(16) }
        setOnClickListener { onClick() }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}

/** A box that says it belongs to [site], as a browser's boxes do, so a password manager offers that site's login. */
class SiteField(ctx: Context, private val site: String) : EditText(ctx) {
    override fun onProvideAutofillStructure(structure: ViewStructure, flags: Int) {
        super.onProvideAutofillStructure(structure, flags)
        structure.setWebDomain("https://$site")   // Android splits off the scheme
    }
}
