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
package com.nadmm.airports.scratchpad

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import android.widget.ImageButton
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.utils.SystemUtils
import com.nadmm.airports.utils.UiUtils.showToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class ScratchPadFragment : FragmentBase(), FreeHandDrawView.EventListener {
    private var mDrawView: FreeHandDrawView? = null
    private var mToolbar: View? = null
    private lateinit var mFadeIn: Animation
    private lateinit var mFadeOut: Animation
    private lateinit var mImgFile: File
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mFadeIn = AnimationUtils.loadAnimation(activity, R.anim.fade_in)
        mFadeOut = AnimationUtils.loadAnimation(activity, R.anim.fade_out)
        mImgFile = SystemUtils.getExternalFile(requireContext(), DIR_NAME, FILE_NAME)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.scratchpad_view, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        mToolbar = findViewById(R.id.toolbar)
        mDrawView = findViewById(R.id.drawing)
        mDrawView!!.setEventListener(this)
        val draw = findViewById<ImageButton>(R.id.action_draw)
        draw!!.setOnClickListener { v: View? -> mDrawView!!.setDrawMode() }
        val erase = findViewById<ImageButton>(R.id.action_erase)
        erase!!.setOnClickListener { v: View? -> mDrawView!!.setEraseMode() }
        val discard = findViewById<ImageButton>(R.id.action_discard)
        discard!!.setOnClickListener { v: View? ->
            mDrawView!!.discardBitmap()
            val file = mImgFile
            sFileScope.launch { file.delete() }
        }
        val share = findViewById<ImageButton>(R.id.action_share)
        share!!.setOnClickListener { v: View? ->
            val saved = saveBitmap()
            viewLifecycleOwner.lifecycleScope.launch {
                // The other app reads the file, so it has to be written first
                saved.join()
                val intent = Intent(Intent.ACTION_SEND)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                intent.type = "image/*"
                val uri = FileProvider.getUriForFile(requireContext(),
                    "com.nadmm.airports.fileprovider", mImgFile)
                intent.putExtra(Intent.EXTRA_STREAM, uri)
                startActivity(Intent.createChooser(intent, "Share Scratchpad"))
            }
        }
        loadBitmap()
    }

    override fun onPause() {
        super.onPause()
        saveBitmap()
    }

    override fun onDestroy() {
        super.onDestroy()
        val bitmap = mDrawView!!.bitmap
        bitmap!!.recycle()
    }

    override fun actionDown() {
        mToolbar?.run {
            startAnimation(mFadeOut)
            visibility = View.INVISIBLE
        }
    }

    override fun actionUp() {
        mToolbar?.run {
            startAnimation(mFadeIn)
            visibility = View.VISIBLE
        }
    }

    /**
     * Writes a copy of the drawing to the file off the main thread. The copy
     * lets drawing carry on, and outlives the view if it is destroyed first.
     */
    private fun saveBitmap(): Job {
        val snapshot = mDrawView!!.bitmap!!.copy(Bitmap.Config.ARGB_8888, false)
        val file = mImgFile
        val context = requireContext().applicationContext
        return sFileScope.launch {
            try {
                // Write to a temporary file first, so the file is never seen half written
                val tmp = File(file.parentFile, "$FILE_NAME.tmp")
                tmp.outputStream().use { snapshot.compress(CompressFormat.PNG, 0, it) }
                if (!tmp.renameTo(file)) throw IOException("Unable to rename $tmp")
            } catch (_: IOException) {
                showToast(context, "Unable to save scratchpad data")
            } finally {
                snapshot.recycle()
            }
        }
    }

    /**
     * Reads the drawing back when the view is created. It runs after any save
     * still in progress, such as the one from before a rotation.
     */
    private fun loadBitmap() {
        val file = mImgFile
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val bitmap = withContext(sFileDispatcher) {
                if (!file.exists()) return@withContext null
                BitmapFactory.decodeFile(file.path) ?: run {
                    file.delete()
                    showToast(context, "Unable to restore scratchpad data")
                    null
                }
            }
            bitmap?.let {
                mDrawView!!.bitmap = it
                it.recycle()
            }
        }
    }

    companion object {
        private const val DIR_NAME = "tmp"
        private const val FILE_NAME = "scratchpad.png"

        /**
         * Runs the file reads and writes one at a time, in order, and keeps a
         * save going after the fragment is gone.
         */
        private val sFileDispatcher = Dispatchers.IO.limitedParallelism(1)
        private val sFileScope = CoroutineScope(SupervisorJob() + sFileDispatcher)
    }
}