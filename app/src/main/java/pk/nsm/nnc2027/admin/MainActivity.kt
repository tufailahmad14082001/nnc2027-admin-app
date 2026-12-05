package pk.nsm.nnc2027.admin

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * NNC 2027 Admin — a WebView shell around the test admin website.
 *
 * Home screen (Option A) with two big buttons:
 *   Admin        -> https://nnc2027-test.pages.dev/demo/admin.html
 *   Gate Scanner -> https://nnc2027-test.pages.dev/demo/scan.html
 *
 * There is NO app bottom bar and NO Exit button: the website's own
 * bottom menu (Students / Statement / Backup / Graphs / Activity)
 * stays fully visible. Back inside a page goes back in the website
 * first, then returns to the home screen. Back on the home screen
 * asks "Exit Application?" (Cancel / Exit) instead of closing at once.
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
        private const val TAB_HOME = -1
        private const val TAB_ADMIN = 0
        private const val TAB_SCAN = 1
    }

    private lateinit var homeView: LinearLayout
    private lateinit var webviewContainer: FrameLayout
    private lateinit var adminWebView: WebView
    private lateinit var scanWebView: WebView
    private lateinit var errorView: LinearLayout
    private var currentTab = TAB_HOME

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

        homeView = findViewById(R.id.home_view)
        webviewContainer = findViewById(R.id.webview_container)
        adminWebView = findViewById(R.id.webview_admin)
        scanWebView = findViewById(R.id.webview_scan)
        errorView = findViewById(R.id.error_view)

        setupWebView(adminWebView, ADMIN_URL)
        setupWebView(scanWebView, SCAN_URL)

        findViewById<Button>(R.id.button_admin).setOnClickListener {
            showTab(TAB_ADMIN)
        }

        findViewById<Button>(R.id.button_scan).setOnClickListener {
            showTab(TAB_SCAN)
        }

        findViewById<Button>(R.id.button_retry).setOnClickListener {
            errorView.visibility = View.GONE
            currentWebView()?.reload()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (currentTab) {
                    TAB_HOME -> showExitDialog()
                    TAB_ADMIN, TAB_SCAN -> {
                        val webView = currentWebView()
                        if (webView != null && webView.canGoBack()) {
                            webView.goBack()
                        } else {
                            showHome()
                        }
                    }
                }
            }
        })

        showHome()
    }

    private fun currentWebView(): WebView? =
        when (currentTab) {
            TAB_ADMIN -> adminWebView
            TAB_SCAN -> scanWebView
            else -> null
        }

    private fun currentLoadFailed(): Boolean =
        if (currentTab == TAB_ADMIN) adminLoadFailed else scanLoadFailed

    private fun showHome() {
        currentTab = TAB_HOME
        homeView.visibility = View.VISIBLE
        webviewContainer.visibility = View.GONE
        adminWebView.onPause()
        scanWebView.onPause()
    }

    private fun showTab(tab: Int) {
        currentTab = tab
        homeView.visibility = View.GONE
        webviewContainer.visibility = View.VISIBLE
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

    private fun showExitDialog() {
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.exit_title)
            .setMessage(R.string.exit_message)
            .setPositiveButton(R.string.exit_confirm) { _, _ -> finish() }
            .setNegativeButton(R.string.exit_cancel, null)
            .create()
        dialog.show()
        // The Exit button is red, like the example the user showed.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(
            ContextCompat.getColor(this, R.color.error_red)
        )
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
        currentWebView()?.onResume()
    }

    override fun onDestroy() {
        adminWebView.destroy()
        scanWebView.destroy()
        super.onDestroy()
    }
}
