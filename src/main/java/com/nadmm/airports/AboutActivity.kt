/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports

import android.graphics.Color
import android.os.Bundle
import android.webkit.WebView
import android.widget.Button
import android.view.View
import android.content.Intent
import androidx.core.net.toUri
import com.nadmm.airports.utils.UiUtils

class AboutActivity : ActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.about_view)
        UiUtils.setupButtonBarInsets(findViewById(R.id.root), findViewById(R.id.button_bar))
        val webView = findViewById<WebView>(R.id.about_content)
        // Transparent, so the theme background shows through the page in
        // light and dark mode alike
        webView.setBackgroundColor(Color.TRANSPARENT)
        webView.loadUrl("file:///android_asset/about.html")
        val btnClose = findViewById<Button>(R.id.btn_close)
        btnClose.setOnClickListener { v: View? -> finish() }
        val btnRate = findViewById<Button>(R.id.btn_rate)
        btnRate.setOnClickListener { v: View? ->
            val urlIntent = Intent(
                Intent.ACTION_VIEW,
                "market://details?id=$packageName".toUri()
            )
            startActivity(urlIntent)
        }
    }
}