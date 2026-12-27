package dev.example.mauvewiki

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.view.View
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.webkit.*
import android.widget.*
import org.json.JSONObject

// base, mantle, surface0, text, subtext0, mauve, lavender, red
private enum class Flavor(val label: String, val dark: Boolean, val c: List<String>) {
    LATTE("Latte", false, "eff1f5 e6e9ef ccd0da 4c4f69 6c6f85 8839ef 7287fd d20f39".split(" ")),
    FRAPPE("Frappé", true, "303446 292c3c 414559 c6d0f5 a5adce ca9ee6 babbf1 e78284".split(" ")),
    MACCHIATO("Macchiato", true, "24273a 1e2030 363a4f cad3f5 a5adcb c6a0f6 b7bdf8 ed8796".split(" ")),
    MOCHA("Mocha", true, "1e1e2e 181825 313244 cdd6f4 a6adc8 cba6f7 b4befe f38ba8".split(" "));

    fun color(i: Int) = Color.parseColor("#" + c[i])
    fun cssVars() = ":root{color-scheme:${if (dark) "dark" else "light"};" +
        "base mantle surface text sub mauve visited red".split(" ")
            .zip(c).joinToString("") { "--${it.first}:#${it.second};" } + "}"
}

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var host = "ja.wikipedia.org"

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val prefs = getPreferences(MODE_PRIVATE)
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        // 未選択なら端末の設定に合わせる
        val flavor = Flavor.values().firstOrNull { it.name == prefs.getString("flavor", null) }
            ?: if (night) Flavor.MOCHA else Flavor.LATTE
        host = prefs.getString("host", host) ?: host
        val css = flavor.cssVars() + assets.open("catppuccin.css").bufferedReader().use { it.readText() }
        val inject = """(function(){
            if(!document.head||document.getElementById('ctp'))return;
            var s=document.createElement('style');s.id='ctp';
            s.textContent=${JSONObject.quote(css)};document.head.appendChild(s);})()"""

        web = WebView(this).apply {
            setBackgroundColor(flavor.color(0))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // 公開前に自分の連絡先へ変更してください
            settings.userAgentString += " MauveReader/0.1 (you@example.com)"
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    if (isWiki(r.url)) return false
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, r.url)) }
                    return true
                }
                override fun onPageStarted(v: WebView, url: String, icon: Bitmap?) {
                    Uri.parse(url).host?.let { host = it }
                }
                override fun onPageCommitVisible(v: WebView, url: String) = v.evaluateJavascript(inject, null)
                override fun onPageFinished(v: WebView, url: String) = v.evaluateJavascript(inject, null)
            }
        }

        val search = EditText(this).apply {
            hint = "検索"
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setTextColor(flavor.color(3))
            setHintTextColor(flavor.color(5))
            setOnEditorActionListener { _, _, _ ->
                val q = text.toString().trim()
                if (q.isNotEmpty()) web.loadUrl("https://$host/w/index.php?search=${Uri.encode(q)}")
                clearFocus()
                false
            }
        }
        fun siteButton(label: String, site: String) = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = label
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            setTextColor(flavor.color(5))
            setOnClickListener { web.loadUrl("https://$site/") }
        }
        val themeButton = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = "配色"
            minWidth = 0
            minimumWidth = 0
            setTextColor(flavor.color(5))
            setOnClickListener { anchor ->
                PopupMenu(this@MainActivity, anchor).apply {
                    Flavor.values().forEach { menu.add(0, it.ordinal, it.ordinal, it.label) }
                    setOnMenuItemClickListener {
                        prefs.edit().putString("flavor", Flavor.values()[it.itemId].name)
                            .putString("host", host).apply()
                        recreate()
                        true
                    }
                    show()
                }
            }
        }
        val bar = LinearLayout(this).apply {
            addView(search, LinearLayout.LayoutParams(0, -2, 1f))
            addView(siteButton("百科", "ja.wikipedia.org"))
            addView(siteButton("辞書", "ja.wiktionary.org"))
            addView(themeButton)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isFocusableInTouchMode = true
            setBackgroundColor(flavor.color(1))
            addView(bar)
            addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
            setOnApplyWindowInsetsListener { v, i ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                    v.setPadding(b.left, b.top, b.right, b.bottom)
                } else @Suppress("DEPRECATION") {
                    v.setPadding(i.systemWindowInsetLeft, i.systemWindowInsetTop,
                        i.systemWindowInsetRight, i.systemWindowInsetBottom)
                }
                i
            }
        }
        setContentView(root)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (flavor.dark) 0 else
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = flavor.color(1)
            window.navigationBarColor = flavor.color(1)
        }
        if (state == null || web.restoreState(state) == null) web.loadUrl("https://$host/")
    }

    private fun isWiki(u: Uri): Boolean {
        val h = u.host ?: return false
        return u.scheme == "https" && (h.endsWith(".wikipedia.org") || h.endsWith(".wiktionary.org"))
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        web.saveState(out)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else @Suppress("DEPRECATION") super.onBackPressed()
    }
}
