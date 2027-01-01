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
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Parcel
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.core.os.BundleCompat
import com.nadmm.airports.Application
import com.nadmm.airports.ui.Feedback
import com.nadmm.airports.ui.copy
import com.nadmm.airports.ui.tryStart

internal enum class ChartFailure { OFFLINE, LOAD, TIMEOUT, WEBVIEW }

// VFRmap's street layer still creates HTTP images. Only upgrade standard OSM raster tile paths.
internal const val STREET_TILE_PATTERN = """^http://(?:[abc]\.)?tile\.openstreetmap\.org/(\d+/\d+/\d+\.png)$"""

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
            if (style.isConnected) return
            document.head.appendChild(style)

            const map = document.getElementById('map')
            if (!map) return
            const streetTile = new RegExp(String.raw`$STREET_TILE_PATTERN`)
            const secureTiles = () => {
                for (const tile of map.querySelectorAll('img.leaflet-tile[src^="http://"]')) {
                    const match = tile.src.match(streetTile)
                    if (match) tile.src = 'https://tile.openstreetmap.org/' + match[1]
                }
            }
            new MutationObserver(secureTiles).observe(map, {subtree: true, childList: true, attributeFilter: ['src']})
            secureTiles()
        })()
    """, null)
}

/** Owned by one Charts entry. Only the attached container and resumed screen use the activity. */
internal class ChartBrowser(
    private val airport: AirportChart,
    saved: Bundle?,
    var offline: Boolean,
) : WebViewClient() {
    private var history = saved?.getBundle(HISTORY)
    private var chart = saved?.let { BundleCompat.getParcelable(it, VIEWPORT, AirportChart::class.java) } ?: airport
    private var view: WebView? = null
    private var context: MutableContextWrapper? = null
    private var feedback: Feedback? = null
    private var awaitingStart = false
    val hasView get() = view != null

    var navigation by mutableIntStateOf(0)
        private set
    var canGoBack by mutableStateOf(false)
        private set
    var loading by mutableStateOf(true)
        private set
    var onMap by mutableStateOf(true)
        private set
    var failure by mutableStateOf(unavailable())
        private set

    private fun unavailable() = when {
        offline -> ChartFailure.OFFLINE
        WebView.getCurrentWebViewPackage() == null -> ChartFailure.WEBVIEW
        else -> null
    }

    fun attach(window: Context): FrameLayout {
        val holder = FrameLayout(window)
        val existing = view
        val web = existing ?: try {
            val wrapper = MutableContextWrapper(window.applicationContext)
            create(wrapper).also {
                context = wrapper
                view = it
            }
        } catch (_: RuntimeException) {
            // WebView may be disabled or updating even if its package was present.
            loading = false
            failure = ChartFailure.WEBVIEW
            return holder
        }
        (web.parent as? ViewGroup)?.removeView(web)
        context?.baseContext = window
        // VFRmap's map needs a viewport with a real height even before the first tile loads.
        holder.addView(web, MATCH_PARENT, MATCH_PARENT)
        if (existing == null) {
            val restored = history?.let(web::restoreState)
            history = null
            if (restored == null) web.loadUrl(chart.url)
        }
        if (feedback != null) web.onResume()
        return holder
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun create(context: Context) = WebView(context).also { web ->
        web.settings.apply {
            // VFRmap's map tiles, layer selector and view position require both.
            javaScriptEnabled = true
            domStorageEnabled = true
            userAgentString = "$userAgentString FlightIntel/${Application.version}"
            allowFileAccess = false
            allowContentAccess = false
            setGeolocationEnabled(false)
        }
        web.webViewClient = this
    }

    fun detach(holder: FrameLayout) {
        val web = view ?: return
        if (web.parent !== holder) return
        web.clearFocus()
        holder.removeView(web)
        context?.baseContext = holder.context.applicationContext
    }

    private fun destroy(web: WebView) {
        view = null
        (web.parent as? ViewGroup)?.removeView(web)
        context = null
        web.destroy()
    }

    fun close() {
        feedback = null
        view?.let(::destroy)
    }

    fun resume(screen: Feedback) {
        feedback = screen
        view?.onResume()
    }

    fun capture() = readChart { }

    fun pause() {
        capture()
        feedback = null
        view?.onPause()
    }

    fun save() = Bundle().apply {
        putParcelable(VIEWPORT, chart)
        // An unchanged map URL loses pans and layer selections. Reopen the last viewport directly
        // unless there is actual page history (e.g. Help or About) for WebView to restore.
        val web = view
        if (web == null) {
            history?.let { putBundle(HISTORY, it) }
        } else if (web.canGoBack() || !onMap) {
            // Leave room in the activity state for the rest of the airport stack.
            val pages = Bundle()
            if (web.saveState(pages) == null) return@apply
            val parcel = Parcel.obtain()
            try {
                parcel.writeBundle(pages)
                if (parcel.dataSize() <= 64 * 1024) putBundle(HISTORY, pages)
            } finally {
                parcel.recycle()
            }
        }
    }

    override fun shouldOverrideUrlLoading(web: WebView, request: WebResourceRequest): Boolean {
        if (web !== view) return true
        if (!request.isForMainFrame) return false
        val url = request.url.toString()
        when (chartLink(url)) {
            ChartLink.MAP -> return false
            ChartLink.PAGE -> {
                if (!onMap || loading || request.method != "GET") return false
                // The provider doesn't update its URL when changing layers or panning. Record
                // the live view in this history entry before following Help or About.
                readChart { current ->
                    val page = navigation
                    web.evaluateJavascript("history.replaceState(history.state, '', '${current.url}')") {
                        if (web === view && navigation == page && feedback != null) {
                            expectNavigation()
                            web.loadUrl(url)
                        }
                    }
                }
            }
            ChartLink.BROWSER -> openBrowser(url)
            ChartLink.BLOCKED -> feedback?.show("This link can’t be opened")
        }
        return true
    }

    // A stalled response can leave the previous document visible before onPageStarted fires.
    // Start the timeout with the action and ignore completions from that previous document.
    private fun expectNavigation() {
        awaitingStart = true
        navigation++
        loading = true
    }

    override fun onPageStarted(web: WebView, url: String, favicon: Bitmap?) {
        if (web !== view || failure != null) return
        if (!awaitingStart) navigation++
        awaitingStart = false
        onMap = chartLink(url) == ChartLink.MAP
        canGoBack = !onMap || web.canGoBack()
        loading = true
    }

    override fun doUpdateVisitedHistory(web: WebView, url: String, isReload: Boolean) {
        if (web === view) canGoBack = !onMap || web.canGoBack()
    }

    override fun onPageCommitVisible(web: WebView, url: String) {
        // A usable map shouldn't wait on a slow image or stylesheet.
        if (onMap && loading) checkMap(web, url, finished = false)
    }

    override fun onPageFinished(web: WebView, url: String) {
        if (web !== view || awaitingStart || web.url != url) return
        canGoBack = !onMap || web.canGoBack()
        if (!onMap) loading = false
        else if (loading) checkMap(web, url, finished = true)
    }

    private fun checkMap(web: WebView, url: String, finished: Boolean) {
        if (web !== view || awaitingStart || web.url != url) return
        val page = navigation
        web.evaluateJavascript(MAP_READY) { ready ->
            if (web !== view || navigation != page || web.url != url) return@evaluateJavascript
            // A missing map script can leave a successful HTML response with an empty map.
            if (ready == "true") loading = false
            else if (finished) fail(web)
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

    fun timeout(page: Int) {
        if (navigation == page && loading) view?.let { fail(it, ChartFailure.TIMEOUT) }
    }

    private fun fail(web: WebView, reason: ChartFailure = ChartFailure.LOAD) {
        if (web !== view) return
        destroy(web)
        awaitingStart = false
        loading = false
        canGoBack = !onMap
        failure = if (offline) ChartFailure.OFFLINE else reason
    }

    fun retry() {
        if (view != null) return
        onMap = true
        canGoBack = false
        failure = unavailable()
        loading = failure == null
    }

    fun back() {
        val web = view
        when {
            web != null && web.canGoBack() -> web.goBack()
            web == null -> retry()
            !onMap -> replace(chart)
        }
    }

    fun reload() {
        val feedback = feedback ?: return
        if (offline) return feedback.offer("Reconnect to reload the chart", "Retry", perform = ::reload)
        if (onMap) readChart(::replace) else view?.let {
            expectNavigation()
            it.reload()
        }
    }

    fun recenter() {
        val feedback = feedback ?: return
        if (offline) return feedback.offer("Reconnect to recenter the chart", "Retry", perform = ::recenter)
        readChart { replace(it.centeredOn(airport)) }
    }

    private fun openBrowser(url: String) {
        val feedback = feedback ?: return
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

    fun readChart(use: (AirportChart) -> Unit) {
        val screen = feedback ?: return
        val web = view
        if (web == null || loading || chartLink(web.url) != ChartLink.MAP) return use(chart)
        val page = navigation
        web.evaluateJavascript(VIEWPORT_SCRIPT) { result ->
            if (web !== view || navigation != page || loading) return@evaluateJavascript
            chart = chart.withViewport(result)
            if (screen === feedback) use(chart)
        }
    }

    private fun replace(target: AirportChart) {
        // Replace the current entry so repeated recenters never add steps to Back.
        val web = view ?: return
        chart = target
        expectNavigation()
        web.evaluateJavascript("window.location.replace('${target.url}')", null)
    }

    private companion object {
        const val HISTORY = "chart.history"
        const val VIEWPORT = "chart.viewport"
        const val MAP_READY = """
            (() => {
                const map = document.getElementById('map')
                return !!map && map.childElementCount > 0 && map.clientHeight > 0
            })()
        """
        const val VIEWPORT_SCRIPT = """
            ['map_type', 'zoom', 'lat', 'lon'].map(key => localStorage.getItem(key))
        """
    }
}
