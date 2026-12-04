package pk.nsm.nnc2027.admin

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.bottomnavigation.BottomNavigationView

/**
 * NNC 2027 Admin — a WebView shell around the test admin website.
 *
 * Two tabs:
 *   Admin        -> https://nnc2027-test.pages.dev/demo/admin.html
 *   Gate Scanner -> https://nnc2027-test.pages.dev/demo/scan.html
 *
 * SECURITY: this app holds NO keys, passwords or secrets. Login happens
 * inside the website itself — the admin/gate key is typed into the
 * website's own login form, exactly as on the website, and every check
 * (login, approve/reject, gate scan) is done by the server. The app
 * never sees, stores or sends any key. It only makes the website
 * easier to reach, like a normal app.
 */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val ADMIN_URL = "https://nnc2027-test.pages.dev/demo/admin.html"
        private const val SCAN_URL = "https://nnc2027-test.pages.dev/demo/scan.html"
        private const val SITE_HOST = "nnc2027-test.pages.dev"
        private const val TAB_ADMIN = 0
        private const val TAB_SCAN = 1
    }

    private lateinit var adminWebView: WebView
    private lateinit var scanWebView: WebView
    private lateinit var errorView: LinearLayout
    private lateinit var bottomNav: BottomNavigationView
    private var currentTab = TAB_ADMIN

    // True when that tab's page failed to load (used to show the Retry box).
    private var adminLoadFailed = false
    private var scanLoadFailed = false

    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var pendingPermissionRequest: PermissionRequest? = null

    // Android camera permission result -> grant or deny the web page's request.
    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val request = pendingPermissionRequest
            pendingPermissionRequest = null
            if (request != null) {
                if (granted) {
                    request.grant(request.resources)
                } else {
                    request.deny()
                    Toast.makeText(
                        this,
                        "Camera permission is needed to scan QR codes.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

    // File picker result -> hand the chosen file(s) back to the web page.
    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = fileChooserCallback
            fileChooserCallback = null
            if (callback != null) {
                val uris = WebChromeClient.FileChooserParams.parseResult(
                    result.resultCode, result.data
                )
                callback.onReceiveValue(uris)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        adminWebView = findViewById(R.id.webview_admin)
        scanWebView = findViewById(R.id.webview_scan)
        errorView = findViewById(R.id.error_view)
        bottomNav = findViewById(R.id.bottom_nav)

        setupWebView(adminWebView, ADMIN_URL)
        setupWebView(scanWebView, SCAN_URL)

        findViewById<Button>(R.id.button_retry).setOnClickListener {
            errorView.visibility = View.GONE
            currentWebView().reload()
        }

        // Select the Admin tab first (before the listener, so it does not fire).
        bottomNav.selectedItemId = R.id.nav_admin

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_admin -> {
                    showTab(TAB_ADMIN)
                    true
                }
                R.id.nav_scan -> {
                    showTab(TAB_SCAN)
                    true
                }
                else -> false
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val webView = currentWebView()
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    finish()
                }
            }
        })

        showTab(TAB_ADMIN)
    }

    private fun currentWebView(): WebView =
        if (currentTab == TAB_ADMIN) adminWebView else scanWebView

    private fun currentLoadFailed(): Boolean =
        if (currentTab == TAB_ADMIN) adminLoadFailed else scanLoadFailed

    private fun showTab(tab: Int) {
        currentTab = tab
        if (tab == TAB_ADMIN) {
            adminWebView.visibility = View.VISIBLE
            scanWebView.visibility = View.GONE
            adminWebView.onResume()
            scanWebView.onPause()
        } else {
            scanWebView.visibility = View.VISIBLE
            adminWebView.visibility = View.GONE
            scanWebView.onResume()
            adminWebView.onPause()
        }
        errorView.visibility = if (currentLoadFailed()) View.VISIBLE else View.GONE
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView(webView: WebView, url: String) {
        val settings: WebSettings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                return handleLink(request.url)
            }

            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                return handleLink(Uri.parse(url))
            }

            // Links inside our own site stay in the app; anything else
            // opens in the phone's browser.
            private fun handleLink(uri: Uri): Boolean {
                return if (uri.host == SITE_HOST) {
                    false
                } else {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                    true
                }
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                setLoadFailed(view, false)
                if (view == currentWebView()) {
                    errorView.visibility = View.GONE
                }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame) {
                    setLoadFailed(view, true)
                    if (view == currentWebView()) {
                        errorView.visibility = View.VISIBLE
                    }
                }
            }

            private fun setLoadFailed(view: WebView, failed: Boolean) {
                if (view == adminWebView) adminLoadFailed = failed
                if (view == scanWebView) scanLoadFailed = failed
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            // The QR scanner asks the page for the camera. Grant it only
            // when Android has also given this app the camera permission.
            override fun onPermissionRequest(request: PermissionRequest) {
                val wanted = request.resources
                val needsCamera = wanted.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                if (!needsCamera) {
                    request.grant(wanted)
                    return
                }
                if (ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    request.grant(wanted)
                } else {
                    // Ask Android for the camera first; when the user
                    // answers, grant or deny the web page's request.
                    pendingPermissionRequest = request
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            }

            // File upload (e.g. the statement PDF on the admin page).
            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                fileChooserCallback?.onReceiveValue(null)
                fileChooserCallback = filePathCallback
                return try {
                    fileChooserLauncher.launch(fileChooserParams.createIntent())
                    true
                } catch (e: Exception) {
                    fileChooserCallback = null
                    Toast.makeText(
                        this@MainActivity,
                        "No file picker available on this phone.",
                        Toast.LENGTH_SHORT
                    ).show()
                    false
                }
            }
        }

        webView.loadUrl(url)
    }

    override fun onPause() {
        super.onPause()
        adminWebView.onPause()
        scanWebView.onPause()
    }

    override fun onResume() {
        super.onResume()
        currentWebView().onResume()
    }

    override fun onDestroy() {
        adminWebView.destroy()
        scanWebView.destroy()
        super.onDestroy()
    }
}
