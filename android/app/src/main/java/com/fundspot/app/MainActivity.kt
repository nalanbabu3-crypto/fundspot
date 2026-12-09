package com.fundspot.app

import android.annotation.SuppressLint
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

/**
 * FundSpot shell. It loads the live web app from GitHub Pages, so every change
 * pushed to docs/index.html reaches installed phones without a new APK.
 * With no internet it uses the last cached copy, then the copy bundled in assets.
 */
class MainActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var swipe: SwipeRefreshLayout
    private var lastLoad = 0L
    @Volatile private var pageAtTop = true   // set by the page: is the visible list scrolled to the very top?
    private var touchStartY = 0f

    /** The page calls this whenever its inner list scrolls. */
    inner class Bridge {
        @JavascriptInterface fun atTop(top: Boolean) { pageAtTop = top }
    }

    // Reports the scroll position of whatever is scrolling inside the page (main list or an open sheet).
    private val scrollWatch = """
        (function(){
          if (window.__fsWatch) return; window.__fsWatch = 1;
          function scroller(){
            var s=[...document.querySelectorAll('.sheet')].find(function(e){return !e.hidden});
            return s ? s.querySelector('.sbody') : document.getElementById('main');
          }
          function report(){ var el=scroller(); FundSpotApp.atTop(!el || el.scrollTop <= 0); }
          document.addEventListener('scroll', report, true);
          document.addEventListener('click', function(){ setTimeout(report, 50); }, true);
          report();
        })();
    """.trimIndent()
    private val liveUrl = BuildConfig.APP_URL
    private val offlineUrl = "file:///android_asset/index.html"

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        swipe = findViewById(R.id.swipe)
        web = findViewById(R.id.web)

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true // keeps the user's inputs between visits
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        web.addJavascriptInterface(Bridge(), "FundSpotApp")
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                val url = req.url.toString()
                if (url.startsWith(liveUrl) || url.startsWith("file:")) return false
                // Scheme links (gov sites etc.) open in the browser
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                return true
            }
            override fun onPageFinished(view: WebView, url: String) {
                swipe.isRefreshing = false
                view.evaluateJavascript(scrollWatch, null)
            }
            override fun onReceivedError(view: WebView, req: WebResourceRequest, err: WebResourceError) {
                if (req.isForMainFrame && !view.url.orEmpty().startsWith("file:")) view.loadUrl(offlineUrl)
            }
        }
        // Pull down to fetch the newest version
        swipe.setOnRefreshListener { load(force = true) }
        val dp = resources.displayMetrics.density
        // Refresh only when the list is already at the very top AND the pull starts
        // in the top part of the screen (the blue header). Scrolling the list back up never refreshes.
        web.setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) touchStartY = e.y
            false
        }
        swipe.setOnChildScrollUpCallback { _, _ -> !pageAtTop || touchStartY > 220 * dp }
        // A longer, deliberate pull is needed, and the spinner stays near the top
        swipe.setDistanceToTriggerSync((150 * dp).toInt())
        swipe.setSlingshotDistance((90 * dp).toInt())
        swipe.setProgressViewOffset(false, 0, (64 * dp).toInt())

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // The app closes its own sheets on Escape
                web.evaluateJavascript(
                    "(function(){var o=[...document.querySelectorAll('.sheet')].find(e=>!e.hidden);if(o){o.hidden=true;return 1}return 0})()"
                ) { r -> if (r == "0") { if (web.canGoBack()) web.goBack() else finish() } }
            }
        })
        if (savedInstanceState != null) web.restoreState(savedInstanceState) else load(force = false)
    }

    override fun onResume() {
        super.onResume()
        // Re-check for the evening update if the app was left open for 3+ hours
        if (lastLoad > 0 && System.currentTimeMillis() - lastLoad > 3 * 60 * 60 * 1000) load(force = true)
    }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); web.saveState(outState) }

    private fun load(force: Boolean) {
        lastLoad = System.currentTimeMillis()
        if (online()) {
            web.settings.cacheMode = if (force) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            web.loadUrl(liveUrl)
        } else {
            web.settings.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
            web.loadUrl(liveUrl)
        }
    }

    private fun online(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
