package com.exerceo.app

import android.annotation.SuppressLint
import android.os.Bundle
import android.util.Log
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.webkit.WebViewAssetLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.Main + job)
    private lateinit var webView: WebView
    private var healthManager: HealthConnectManager? = null
    private var permissionWaiter: CompletableDeferred<Unit>? = null

    private val permissionLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) {
        permissionWaiter?.complete(Unit)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(0xFF090911.toInt()),
            navigationBarStyle = SystemBarStyle.dark(0xFF090911.toInt()),
        )
        setContentView(R.layout.activity_main)
        WebView.setWebContentsDebuggingEnabled(true)
        val root = findViewById<View>(R.id.root)
        webView = findViewById(R.id.webView)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            view.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(root)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.cacheMode = WebSettings.LOAD_DEFAULT
        webView.settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

        val assetLoader = WebViewAssetLoader.Builder()
            .setDomain("exerceo.covium.tech")
            .addPathHandler("/android/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }
        }
        webView.addJavascriptInterface(HealthConnectBridge(this, scope), "ExerceoNative")
        prepareHealthConnect()
        ActivitySyncScheduler.ensure(applicationContext)
        webView.loadUrl(BuildConfig.WEB_URL)
    }

    override fun onDestroy() {
        job.cancel()
        super.onDestroy()
    }

    suspend fun availabilityJson(): String {
        val status = when (HealthConnectClient.getSdkStatus(this)) {
            HealthConnectClient.SDK_AVAILABLE -> "available"
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> "install"
            else -> "unavailable"
        }
        val result = JSONObject().put("status", status)
        if (status != "available") {
            return result.toString()
        }
        try {
            if (healthManager == null) {
                prepareHealthConnect()
            }
            val manager = healthManager
            if (manager != null) {
                val access = manager.backgroundReadAccess(manager.grantedPermissions())
                result.put("backgroundAccess", access.value)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("Exerceo", "[FIX] Could not check Health Connect background access", error)
        }
        return result.toString()
    }

    suspend fun requestHealthPermissions(includeBackground: Boolean): String {
        val manager = healthManager
            ?: run {
                prepareHealthConnect()
                healthManager
            }
            ?: return JSONObject()
                .put("granted", false)
                .put("backgroundAccess", BackgroundReadAccess.UNAVAILABLE.value)
                .toString()
        var granted = manager.grantedPermissions()
        val missing = manager.missingPermissions(granted, includeBackground)
        if (missing.isNotEmpty()) {
            val pending = permissionWaiter
            if (pending != null) {
                pending.await()
            } else {
                val waiter = CompletableDeferred<Unit>()
                permissionWaiter = waiter
                try {
                    permissionLauncher.launch(missing)
                    waiter.await()
                } finally {
                    permissionWaiter = null
                }
            }
            granted = manager.grantedPermissions()
        }
        return JSONObject()
            .put("granted", granted.containsAll(manager.dataPermissions))
            .put("backgroundAccess", manager.backgroundReadAccess(granted).value)
            .toString()
    }

    fun setNativeSession(token: String, apiBase: String): String {
        SessionStore.save(applicationContext, token, apiBase)
        ActivitySyncScheduler.schedule(applicationContext)
        return JSONObject().put("ok", true).toString()
    }

    fun clearNativeSession(): String {
        SessionStore.clear(applicationContext)
        ActivitySyncScheduler.cancel(applicationContext)
        return JSONObject().put("ok", true).toString()
    }

    suspend fun readHealthRange(startIso: String, endIso: String): String {
        val manager = healthManager ?: throw IllegalStateException("Health Connect unavailable")
        return withContext(Dispatchers.IO) {
            manager.readRange(startIso, endIso).toString()
        }
    }

    fun resolveJs(id: String, payloadJson: String) {
        scope.launch {
            val encoded = JSONObject.quote(payloadJson)
            webView.evaluateJavascript("window.__exerceoResolve && window.__exerceoResolve('$id', $encoded);", null)
        }
    }

    fun rejectJs(id: String, message: String) {
        scope.launch {
            val encoded = JSONObject.quote(message)
            webView.evaluateJavascript("window.__exerceoReject && window.__exerceoReject('$id', $encoded);", null)
        }
    }

    private fun prepareHealthConnect() {
        val status = HealthConnectClient.getSdkStatus(this)
        if (status != HealthConnectClient.SDK_AVAILABLE) {
            return
        }
        val client = HealthConnectClient.getOrCreate(this)
        healthManager = HealthConnectManager(client)
    }
}
