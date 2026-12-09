package com.fundspot.app

import android.annotation.SuppressLint
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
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
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                val url = req.url.toString()
                if (url.startsWith(liveUrl) || url.startsWith("file:")) return false
                // Scheme links (gov sites etc.) open in the browser
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                return true
            }
            override fun onPageFinished(view: WebView, url: String) { swipe.isRefreshing = false }
            override fun onReceivedError(view: WebView, req: WebResourceRequest, err: WebResourceError) {
                if (req.isForMainFrame && !view.url.orEmpty().startsWith("file:")) view.loadUrl(offlineUrl)
            }
        }
        // Pull down to fetch the newest version
        swipe.setOnRefreshListener { load(force = true) }
        swipe.setOnChildScrollUpCallback { _, _ -> web.scrollY > 0 }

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
