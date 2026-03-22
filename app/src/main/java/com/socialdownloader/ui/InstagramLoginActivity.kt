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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        // Clear old cookies so we always get a fresh login
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            // Mobile Chrome UA — Instagram shows its standard mobile login page
            userAgentString = "Mozilla/5.0 (Linux; Android 13; Pixel 7) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0.0.0 Mobile Safari/537.36"
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = false

            override fun onPageFinished(view: WebView, url: String) {
                // Once the user is redirected away from login/signup pages,
                // they are logged in — grab the session cookies
                if (url.contains("instagram.com") &&
                    !url.contains("accounts/login") &&
                    !url.contains("accounts/emailsignup") &&
                    !url.contains("challenge")
                ) {
                    val cookies = CookieManager.getInstance()
                        .getCookie("https://www.instagram.com") ?: return
                    if (cookies.contains("sessionid")) {
                        InstagramPrefs.saveCookies(this@InstagramLoginActivity, cookies)
                        setResult(RESULT_OK)
                        finish()
                    }
                }
            }
        }

        webView.loadUrl("https://www.instagram.com/accounts/login/")
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }
}
