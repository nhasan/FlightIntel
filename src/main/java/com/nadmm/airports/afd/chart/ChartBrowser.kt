/*
 * FlightIntel for Pilots
 *
 * Copyright 2026 Nadeem Hasan <nhasan@nadmm.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.nadmm.airports.afd.chart

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.ViewGroup.LayoutParams
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.core.os.BundleCompat
import com.nadmm.airports.ui.Feedback
import com.nadmm.airports.ui.copy
import com.nadmm.airports.ui.tryStart

internal enum class ChartFailure { OFFLINE, LOAD, WEBVIEW }

/** Keep the tiles edge to edge, moving only web controls and credits clear of system UI. */
internal fun WebView.insetChartControls(left: Int, top: Int, right: Int, bottom: Int) {
    if (chartLink(url) != ChartLink.MAP) return
    evaluateJavascript("""
        (() => {
            const style = document.getElementById('flightintel-insets') || document.createElement('style')
            style.id = 'flightintel-insets'
            style.textContent = `
                #main_toolbar { left: ${left + 10}px; top: ${top + 10}px; max-width: calc(100% - ${left + right + 84}px); }
                #menu_pulldown { min-height: 32px; font-size: 14px; }
                #query_box { min-height: 26px; }
                .leaflet-top { top: ${top}px; }
                .leaflet-right { right: ${right}px; }
                .leaflet-bottom { bottom: ${bottom}px; }
            `
            if (!style.isConnected) document.head.appendChild(style)
        })()
    """, null)
}

/** Owned by one activity. AndroidView attaches and releases the WebView, including after a renderer failure. */
internal class ChartBrowser(
    private val airport: AirportChart,
    saved: Bundle?,
    private val offline: () -> Boolean,
    private val feedback: Feedback,
) : WebViewClient() {
    private var history = saved?.getBundle(HISTORY)
    private var chart = saved?.let { BundleCompat.getParcelable(it, VIEWPORT, AirportChart::class.java) } ?: airport
    private var view: WebView? = null

    var loading by mutableStateOf(true)
        private set
    var onMap by mutableStateOf(true)
        private set
    var failure by mutableStateOf(unavailable())
        private set

    private fun unavailable() = when {
        offline() -> ChartFailure.OFFLINE
        WebView.getCurrentWebViewPackage() == null -> ChartFailure.WEBVIEW
        else -> null
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun create(context: Context): WebView = WebView(context).also { web ->
        view = web
        // WebView treats a wrap-content host as a document with no intrinsic height.
        // VFRmap sizes the map to 100% of the viewport, even when its tiles have loaded.
        web.layoutParams = LayoutParams(MATCH_PARENT, MATCH_PARENT)
        web.settings.apply {
            // VFRmap's map tiles, layer selector and view position require both.
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setGeolocationEnabled(false)
        }
        web.webViewClient = this
        val restored = history?.let(web::restoreState)
        history = null
        if (restored == null) web.loadUrl(chart.url)
    }

    fun release(web: WebView) {
        if (view === web) view = null
        web.destroy()
    }

    fun resume() = view?.onResume()

    fun capture() = readChart { }

    fun pause() {
        capture()
        view?.onPause()
    }

    fun save(out: Bundle) {
        out.putParcelable(VIEWPORT, chart)
        // An unchanged map URL loses pans and layer selections. Reopen the last viewport directly
        // unless there is actual page history (e.g. Help or About) for WebView to restore.
        val web = view
        if (web != null && (web.canGoBack() || !onMap)) {
            out.putBundle(HISTORY, Bundle().also { web.saveState(it) })
        }
    }

    override fun shouldOverrideUrlLoading(web: WebView, request: WebResourceRequest): Boolean {
        if (!request.isForMainFrame) return false
        val url = request.url.toString()
        when (chartLink(url)) {
            ChartLink.MAP -> return false
            ChartLink.PAGE -> {
                if (!onMap || loading || request.method != "GET") return false
                // The provider doesn't update its URL when changing layers or panning. Record
                // the live view in this history entry before following Help or About.
                readChart { current ->
                    web.evaluateJavascript("history.replaceState(history.state, '', '${current.url}')") {
                        if (web === view) web.loadUrl(url)
                    }
                }
            }
            ChartLink.BROWSER -> openBrowser(url)
            ChartLink.BLOCKED -> feedback.show("This link can’t be opened")
        }
        return true
    }

    override fun onPageStarted(web: WebView, url: String, favicon: Bitmap?) {
        if (web !== view || failure != null) return
        onMap = chartLink(url) == ChartLink.MAP
        loading = true
    }

    override fun onPageFinished(web: WebView, url: String) {
        if (web !== view || failure != null || web.url != url) return
        if (!onMap) {
            loading = false
            return
        }
        // A missing map script can leave a successful HTML response with an empty map.
        web.evaluateJavascript(EMPTY_MAP) { empty ->
            if (web !== view || failure != null || web.url != url) return@evaluateJavascript
            if (empty == "true") fail(web) else loading = false
        }
    }

    override fun onReceivedError(web: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) fail(web)
    }

    override fun onReceivedHttpError(web: WebView, request: WebResourceRequest, response: WebResourceResponse) {
        if (request.isForMainFrame) fail(web)
    }

    override fun onRenderProcessGone(web: WebView, detail: RenderProcessGoneDetail): Boolean {
        fail(web)
        return true
    }

    private fun fail(web: WebView) {
        if (web !== view) return
        view = null
        failure = if (offline()) ChartFailure.OFFLINE else ChartFailure.LOAD
    }

    fun retry() {
        onMap = true
        loading = true
        failure = unavailable()
    }

    fun back(finish: () -> Unit) {
        val web = view
        when {
            web != null && web.canGoBack() -> web.goBack()
            failure != null && !onMap -> retry()
            else -> finish()
        }
    }

    fun reload() {
        if (offline()) return feedback.offer("Reconnect to reload the chart", "Retry", perform = ::reload)
        if (onMap) readChart(::replace) else view?.reload()
    }

    fun recenter() {
        if (offline()) return feedback.offer("Reconnect to recenter the chart", "Retry", perform = ::recenter)
        readChart { replace(it.centeredOn(airport)) }
    }

    private fun openBrowser(url: String) {
        if (!feedback.context.tryStart(Intent(Intent.ACTION_VIEW, url.toUri()))) {
            feedback.offer("No browser available", "Copy link", url) { feedback.copy("Link", url) }
        }
    }

    fun open() {
        val url = view?.url
        if (url != null && chartLink(url) == ChartLink.PAGE) openBrowser(url)
        else readChart { openBrowser(it.url) }
    }

    fun share(send: (AirportChart) -> Unit) = readChart { send(it.centeredOn(airport)) }

    private fun readChart(use: (AirportChart) -> Unit) {
        val web = view
        if (web == null || loading || chartLink(web.url) != ChartLink.MAP) return use(chart)
        web.evaluateJavascript(VIEWPORT_SCRIPT) { result ->
            if (web !== view || loading) return@evaluateJavascript
            chart = chart.withViewport(result)
            use(chart)
        }
    }

    private fun replace(target: AirportChart) {
        // Replace the current entry so repeated recenters never add steps to Back.
        chart = target
        view?.evaluateJavascript("window.location.replace('${target.url}')", null)
    }

    private companion object {
        const val HISTORY = "chart.history"
        const val VIEWPORT = "chart.viewport"
        const val EMPTY_MAP = """
            (() => {
                const map = document.getElementById('map')
                return !!map && (!map.childElementCount || !map.clientHeight)
            })()
        """
        const val VIEWPORT_SCRIPT = """
            ['map_type', 'zoom', 'lat', 'lon'].map(key => localStorage.getItem(key))
        """
    }
}
