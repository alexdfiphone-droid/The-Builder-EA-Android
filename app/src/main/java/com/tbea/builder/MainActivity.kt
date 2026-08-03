package com.tbea.builder

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView
    private lateinit var downloadHelper: FileDownloadHelper
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null
    private var pendingDownloadUrl: String? = null
    private var pendingDownloadName: String? = null
    private var pendingMimeType: String? = null

    private val fileChooserLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, data)
            fileUploadCallback?.onReceiveValue(uris)
            fileUploadCallback = null
        } else {
            fileUploadCallback?.onReceiveValue(null)
            fileUploadCallback = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        setContentView(R.layout.activity_main)
        webView = findViewById(R.id.webView)
        downloadHelper = FileDownloadHelper(this)
        setupWebView(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1 && resultCode == Activity.RESULT_OK) {
            val uris = WebChromeClient.FileChooserParams.parseResult(resultCode, data)
            fileUploadCallback?.onReceiveValue(uris)
            fileUploadCallback = null
        } else if (requestCode == 1) {
            fileUploadCallback?.onReceiveValue(null)
            fileUploadCallback = null
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView(savedInstanceState: Bundle?) {
        val webSettings = webView.settings
        webSettings.javaScriptEnabled = true
        webSettings.domStorageEnabled = true
        webSettings.databaseEnabled = true
        webSettings.allowFileAccess = true
        webSettings.allowContentAccess = true
        webSettings.setSupportZoom(false)
        webSettings.builtInZoomControls = false
        webSettings.cacheMode = WebSettings.LOAD_DEFAULT
        webSettings.setSupportMultipleWindows(true)
        webSettings.loadsImagesAutomatically = true
        webSettings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        webSettings.javaScriptCanOpenWindowsAutomatically = true
        webSettings.setSupportMultipleWindows(false)
        webSettings.allowUniversalAccessFromFileURLs = true
        webSettings.allowFileAccessFromFileURLs = true
        webSettings.setDomStorageEnabled(true)
        webSettings.setDatabaseEnabled(true)
        webSettings.setSavePassword(false)
        webSettings.setSaveFormData(false)
        webSettings.setSupportZoom(false)
        webSettings.cacheMode = WebSettings.LOAD_NO_CACHE
        webSettings.setAllowFileAccess(true)
        webSettings.setAllowContentAccess(true)
        webSettings.setAllowFileAccessFromFileURLs(true)
        webSettings.setAllowUniversalAccessFromFileURLs(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webSettings.safeBrowsingEnabled = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            WebSettingsCompat.setForceDark(webSettings, WebSettingsCompat.FORCE_DARK_ON)
        }

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.addJavascriptInterface(object : Any() {
            @JavascriptInterface
            fun saveFile(base64Data: String, fileName: String, mimeType: String) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q || ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
                    downloadHelper.saveBase64File(base64Data, fileName, mimeType)
                } else {
                    pendingDownloadName = fileName
                    pendingMimeType = mimeType
                    pendingDownloadUrl = base64Data
                    ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1001)
                }
            }

            @JavascriptInterface
            fun shareFile(base64Data: String, fileName: String, mimeType: String) {
                downloadHelper.shareBase64File(base64Data, fileName, mimeType)
            }

            @JavascriptInterface
            fun getAppVersion(): String = BuildConfig.VERSION_NAME
        }, "AndroidBridge")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                return if (url.startsWith("http://") || url.startsWith("https://")) {
                    if (url.contains("mailto:") || url.contains("tel:")) {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        true
                    } else if (url.contains("download") || url.contains(".mq5") || url.contains(".csv") || url.contains(".zip") || url.contains(".txt") || url.contains(".html")) {
                        downloadFile(url)
                        true
                    } else {
                        false
                    }
                } else {
                    false
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                view?.evaluateJavascript(
                    """
                    window.AndroidBridge = window.AndroidBridge || {};
                    window.AndroidBridge.saveFile = function(base64Data, fileName, mimeType){window.AndroidBridge.saveFile(base64Data, fileName, mimeType)};
                    window.AndroidBridge.getAppVersion = function(){return window.AndroidBridge.getAppVersion();};
                    window.AndroidBridge.shareFile = function(base64Data, fileName, mimeType){window.AndroidBridge.shareFile(base64Data, fileName, mimeType)};
                    document.addEventListener('click', function(e){
                        const a = e.target.closest('a');
                        if (a && a.href && (a.href.includes('.mq5') || a.href.includes('.csv') || a.href.includes('.zip') || a.href.includes('.txt') || a.href.includes('.html') || a.href.startsWith('blob:')) {
                            e.preventDefault();
                            window.AndroidBridge.saveFile ? window.AndroidBridge.saveFile('', a.href, 'application/octet-stream') : null;
                        }
                    });
                    """,
                    null
                )
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                fileUploadCallback = filePathCallback
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "*/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                }
                fileChooserLauncher.launch(Intent.createChooser(intent, "Seleziona file"))
                return true
            }
        }

        webView.setDownloadListener { url, _, _, _, _ ->
            downloadFile(url)
        }

        webView.setBackgroundColor(0x000000)
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            webView.loadUrl("file:///android_asset/index.html")
        }
    }

    private fun downloadFile(url: String) {
        if (url.startsWith("blob:")) {
            pendingDownloadUrl = url
            pendingDownloadName = "download-${System.currentTimeMillis()}.bin"
            pendingMimeType = "application/octet-stream"
            Toast.makeText(this, "Download blob in elaborazione...", Toast.LENGTH_SHORT).show()
            return
        }
        val request = android.webkit.DownloadManager.Request(Uri.parse(url))
        request.setAllowedNetworkTypes(android.webkit.DownloadManager.Request.NETWORK_WIFI or android.webkit.DownloadManager.Request.NETWORK_MOBILE)
        request.setNotificationVisibility(android.webkit.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "TheBuilderEA/${url.substringAfterLast('/')}")
        val dm = getSystemService(DOWNLOAD_SERVICE) as android.webkit.DownloadManager
        dm.enqueue(request)
    }

    override fun onRequestPermissionsResult(requestCode: Int, grantResults: IntArray, deviceId: Int) {
        super.onRequestPermissionsResult(requestCode, grantResults, deviceId)
        if (requestCode == 1001 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            pendingDownloadUrl?.let { _ ->
                if (pendingDownloadName != null && pendingMimeType != null) {
                    downloadHelper.saveBase64File(pendingDownloadUrl.orEmpty(), pendingDownloadName.orEmpty(), pendingMimeType.orEmpty())
                }
            }
        }
    }
}
