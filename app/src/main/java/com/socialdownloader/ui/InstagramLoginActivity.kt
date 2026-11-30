package com.socialdownloader.ui

import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import com.socialdownloader.utils.InstagramPrefs

class InstagramLoginActivity : ComponentActivity() {

    private lateinit var webView: WebView
    private var loginCompleted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            // Mobile Chrome UA — Instagram shows its standard mobile login page
            userAgentString = "Mozilla/5.0 (Linux; Android 13; Pixel 7) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/124.0.0.0 Mobile Safari/537.36"
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = false

            override fun onPageFinished(view: WebView, url: String) {
                checkSessionCookies(url)
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (url != null) checkSessionCookies(url)
            }
        }

        // Wait for old cookies to be cleared before loading the login page
        cookieManager.removeAllCookies {
            cookieManager.flush()
            webView.loadUrl("https://www.instagram.com/accounts/login/")
        }
    }

    private fun checkSessionCookies(url: String) {
        if (loginCompleted) return
        if (!url.contains("instagram.com") ||
            url.contains("accounts/login") ||
            url.contains("accounts/emailsignup") ||
            url.contains("challenge")
        ) return

        val cookieManager = CookieManager.getInstance()
        cookieManager.flush()
        val cookies = cookieManager.getCookie("https://www.instagram.com") ?: return
        if (cookies.contains("sessionid")) {
            loginCompleted = true
            InstagramPrefs.saveCookies(this, cookies)
            setResult(RESULT_OK)
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }
}
