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
import android.graphics.Bitmap.CompressFormat
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import android.widget.ImageButton
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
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

/**
 * A scratch pad to write on, kept as strokes (see [FreeHandDrawView]):
 * draw, erase whole strokes, undo, clear (undoable for a while), share as an
 * image. The screen stays on while it's shown, for copying a clearance.
 */
class ScratchPadFragment : FragmentBase(), FreeHandDrawView.EventListener {
    private var mDrawView: FreeHandDrawView? = null
    private var mToolbar: View? = null
    private var mDraw: ImageButton? = null
    private var mErase: ImageButton? = null
    private var mUndo: ImageButton? = null
    private var mSnackbar: Snackbar? = null
    private lateinit var mFadeIn: Animation
    private lateinit var mFadeOut: Animation
    private lateinit var mDir: File

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mFadeIn = AnimationUtils.loadAnimation(activity, R.anim.fade_in)
        mFadeOut = AnimationUtils.loadAnimation(activity, R.anim.fade_out)
        mDir = SystemUtils.getExternalFile(requireContext(), DIR_NAME, STROKES_FILE).parentFile!!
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
        val drawView = findViewById<FreeHandDrawView>(R.id.drawing)!!
        mDrawView = drawView
        drawView.setEventListener(this)
        mDraw = findViewById<ImageButton>(R.id.action_draw)!!.apply {
            setOnClickListener { setMode(FreeHandDrawView.Mode.DRAW) }
        }
        mErase = findViewById<ImageButton>(R.id.action_erase)!!.apply {
            setOnClickListener { setMode(FreeHandDrawView.Mode.ERASE) }
        }
        mUndo = findViewById<ImageButton>(R.id.action_undo)!!.apply {
            setOnClickListener { drawView.undo() }
        }
        findViewById<ImageButton>(R.id.action_discard)!!.setOnClickListener { clear() }
        findViewById<ImageButton>(R.id.action_share)!!.setOnClickListener { share() }
        setMode(drawView.mode)
        changed()
        load()
    }

    override fun onResume() {
        super.onResume()
        // For copying a clearance: the screen shouldn't sleep part way
        requireActivity().window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onPause() {
        super.onPause()
        requireActivity().window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        save()
    }

    override fun onDestroyView() {
        mSnackbar?.dismiss()
        mDrawView = null
        super.onDestroyView()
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

    override fun changed() {
        val canUndo = mDrawView?.strokes?.canUndo == true
        mUndo?.isEnabled = canUndo
        mUndo?.alpha = if (canUndo) 1f else DISABLED_ALPHA
    }

    /** Draws or erases, the button for it shown as chosen */
    private fun setMode(mode: FreeHandDrawView.Mode) {
        mDrawView?.mode = mode
        mDraw?.isSelected = mode == FreeHandDrawView.Mode.DRAW
        mErase?.isSelected = mode == FreeHandDrawView.Mode.ERASE
    }

    /** Clears the pad, with a while to undo it */
    private fun clear() {
        val drawView = mDrawView ?: return
        if (drawView.strokes.isEmpty) return
        drawView.clear()
        mSnackbar = Snackbar.make(drawView, "Scratch pad cleared", Snackbar.LENGTH_LONG)
            .setAction("Undo") { mDrawView?.undo() }
            .apply { show() }
    }

    private fun share() {
        val image = mDrawView?.render() ?: return
        val file = File(mDir, SHARE_FILE)
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            // The other app reads the file, so it has to be written first
            val written = withContext(sFileDispatcher) {
                try {
                    file.outputStream().use { image.compress(CompressFormat.PNG, 0, it) }
                    true
                } catch (_: IOException) {
                    false
                } finally {
                    image.recycle()
                }
            }
            if (!written) {
                showToast(context, "Unable to share the scratch pad")
                return@launch
            }
            val uri = FileProvider.getUriForFile(context, "com.nadmm.airports.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
            startActivity(Intent.createChooser(intent, "Share Scratchpad"))
        }
    }

    /**
     * Writes the strokes to their file off the main thread, through a
     * temporary file so it's never seen half written; and once what an image
     * saved before strokes showed has been cleared, deletes that image.
     */
    private fun save(): Job {
        val pad = mDrawView?.strokes ?: return Job().apply { complete() }
        val text = pad.save()
        val keepImage = pad.background
        val dir = mDir
        val context = requireContext().applicationContext
        return sFileScope.launch {
            try {
                val tmp = File(dir, "$STROKES_FILE.tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(File(dir, STROKES_FILE))) throw IOException("Unable to rename $tmp")
                if (!keepImage) File(dir, IMAGE_FILE).delete()
            } catch (_: IOException) {
                showToast(context, "Unable to save scratchpad data")
            }
        }
    }

    /**
     * Reads the pad back when the view is created, after any save still in
     * progress, such as the one from before a rotation: its strokes, and an
     * image saved before strokes, as ink.
     */
    private fun load() {
        val dir = mDir
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val (strokes, ink) = withContext(sFileDispatcher) {
                val strokesFile = File(dir, STROKES_FILE)
                val strokes = if (strokesFile.exists()) ScratchPadStrokes.parse(strokesFile.readText()) else emptyList()
                val image = File(dir, IMAGE_FILE)
                val ink = if (image.exists()) {
                    BitmapFactory.decodeFile(image.path)?.let { bitmap ->
                        FreeHandDrawView.inkOf(bitmap).also { bitmap.recycle() }
                    } ?: run {
                        image.delete()
                        showToast(context, "Unable to restore scratchpad data")
                        null
                    }
                } else null
                strokes to ink
            }
            val drawView = mDrawView ?: return@launch
            drawView.strokes.load(strokes, background = ink != null)
            drawView.backgroundInk = ink
            changed()
        }
    }

    companion object {
        private const val DIR_NAME = "tmp"
        private const val STROKES_FILE = "scratchpad.strokes"
        /** The pad as saved before strokes, an image; kept, as ink, until cleared */
        private const val IMAGE_FILE = "scratchpad.png"
        private const val SHARE_FILE = "scratchpad-share.png"
        private const val DISABLED_ALPHA = 0.38f

        /**
         * Runs the file reads and writes one at a time, in order, and keeps a
         * save going after the fragment is gone.
         */
        private val sFileDispatcher = Dispatchers.IO.limitedParallelism(1)
        private val sFileScope = CoroutineScope(SupervisorJob() + sFileDispatcher)
    }
}
