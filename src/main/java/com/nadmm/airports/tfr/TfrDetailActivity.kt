/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.os.BundleCompat
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.fragmentSideInsets
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.map.rememberDetailMapState
import kotlinx.coroutines.launch

class TfrDetailActivity : ActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val args = intent.extras ?: return finish()
        val tfr = BundleCompat.getSerializable(args, TfrListActivity.EXTRA_TFR, Tfr::class.java)
            ?: return finish()
        val cachedAt = if (args.containsKey(TfrListActivity.EXTRA_CACHED_AT)) {
            args.getLong(TfrListActivity.EXTRA_CACHED_AT)
        } else null
        val previewAt = if (args.containsKey(TfrListActivity.EXTRA_PREVIEW_AT)) {
            args.getLong(TfrListActivity.EXTRA_PREVIEW_AT)
        } else null
        setContent { FlightIntelTheme { Details(tfr, cachedAt, previewAt) } }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Details(tfr: Tfr, cachedAt: Long?, previewAt: Long?) {
        val now = previewAt ?: liveTimeMillis()
        val hasMap = tfr.shapes.isNotEmpty()
        val map = rememberDetailMapState()
        val pager = rememberPagerState { if (hasMap) 2 else 1 }
        val scope = rememberCoroutineScope()
        val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(
            canScroll = { pager.settledPage == 0 },
        )
        Scaffold(Modifier.nestedScroll(scrollBehavior.nestedScrollConnection), topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.tfr_details)) },
                    scrollBehavior = scrollBehavior.takeIf { pager.currentPage == 0 },
                    navigationIcon = {
                        IconButton(onClick = ::finish) {
                            Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Back")
                        }
                    },
                )
                if (hasMap) {
                    PrimaryTabRow(selectedTabIndex = pager.currentPage,
                        modifier = Modifier.windowInsetsPadding(fragmentSideInsets)) {
                        listOf("Text", "Map").forEachIndexed { index, title ->
                            Tab(
                                selected = pager.currentPage == index,
                                onClick = { scope.launch { pager.animateScrollToPage(index) } },
                                text = { Text(title) },
                            )
                        }
                    }
                }
                Column(Modifier.windowInsetsPadding(fragmentSideInsets)) {
                    previewAt?.let { TfrPreviewBanner(this@TfrDetailActivity, it) }
                    cachedAt?.let { TfrCacheWarning(this@TfrDetailActivity, it) }
                }
            }
        }) { padding ->
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                // On the map, every horizontal drag belongs to the map.
                userScrollEnabled = pager.settledPage == 0,
            ) { page ->
                if (page == 0) Box(Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets)) {
                    TfrDetailScreen(this@TfrDetailActivity, tfr, now, ::copyText, ::shareText)
                } else {
                    TfrDetailMap(this@TfrDetailActivity, remember(tfr) { TfrRow(tfr) }, now, map)
                }
            }
        }
    }

    private fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, "Share TFR"))
    }

    @Suppress("UsePropertyAccessSyntax")
    private fun copyText(text: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("TFR", text))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(this, "TFR copied", Toast.LENGTH_SHORT).show()
        }
    }
}
