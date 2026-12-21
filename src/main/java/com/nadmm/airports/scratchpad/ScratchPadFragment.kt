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

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap.CompressFormat
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.PopupMenu
import androidx.core.content.FileProvider
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import com.google.android.material.button.MaterialButton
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
 * image. A template, a clearance or an ATIS form, can be written into, each
 * on its own pad. The screen stays on while it's shown, for copying a clearance.
 */
class ScratchPadFragment : FragmentBase(), FreeHandDrawView.EventListener {
    private var mDrawView: FreeHandDrawView? = null
    private var mDraw: ImageButton? = null
    private var mErase: ImageButton? = null
    private var mUndo: ImageButton? = null
    private var mTemplateButton: MaterialButton? = null
    private var mTemplate = ScratchPadTemplate.BLANK
    // The pads read so far, by template; each keeps its own undo
    private val mPads = HashMap<ScratchPadTemplate, ScratchPadStrokes>()
    private var mSnackbar: Snackbar? = null
    // Pads that couldn't be read, kept through rotation but never saved
    private val mModel: ScratchPadViewModel by viewModels()
    private var loadJob: Job? = null

    /** Where the pads are kept; null while shared storage is unavailable, so asked for on each use */
    private fun directory(): File? = SystemUtils.getExternalDir(requireContext(), DIR_NAME)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.scratchpad_view, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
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
        mTemplateButton = findViewById<MaterialButton>(R.id.action_template)!!.apply {
            setOnClickListener { chooseTemplate(it) }
        }
        setMode(drawView.mode)
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        showTemplate(ScratchPadTemplate.of(prefs.getString(TEMPLATE_KEY, null)))
    }

    private fun chooseTemplate(anchor: View) {
        PopupMenu(requireContext(), anchor).apply {
            ScratchPadTemplate.entries.forEach { template ->
                menu.add(0, template.ordinal, template.ordinal, template.title).apply {
                    isCheckable = true
                    isChecked = template == mTemplate
                }
            }
            menu.setGroupCheckable(0, true, true)
            setOnMenuItemClickListener { item ->
                val template = ScratchPadTemplate.entries[item.itemId]
                if (template != mTemplate) {
                    PreferenceManager.getDefaultSharedPreferences(requireContext()).edit()
                        .putString(TEMPLATE_KEY, template.name).apply()
                    showTemplate(template)
                }
                true
            }
            show()
        }
    }

    /** Shows [template] and its pad, reading the pad the first time */
    private fun showTemplate(template: ScratchPadTemplate) {
        val drawView = mDrawView ?: return
        // Its undo would act on the pad shown before
        mSnackbar?.dismiss()
        loadJob?.cancel()
        mTemplate = template
        drawView.template = template
        mTemplateButton?.text = template.title
        val pad = mPads[template] ?: mModel.unsaved[template]
        displayPad(pad)
        if (pad == null) load(template)
    }

    /** Nothing to draw on or share until the pad is read, even when that's slow */
    private fun displayPad(pad: ScratchPadStrokes?) {
        val drawView = mDrawView ?: return
        drawView.strokes = pad ?: ScratchPadStrokes()
        drawView.isEnabled = pad != null
        mDraw?.isEnabled = pad != null
        mErase?.isEnabled = pad != null
        findViewById<ImageButton>(R.id.action_discard)?.isEnabled = pad != null
        findViewById<ImageButton>(R.id.action_share)?.isEnabled = pad != null
        changed()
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
        loadJob = null
        mDrawView = null
        super.onDestroyView()
    }

    override fun actionDown() {
        // Its undo would take what's being drawn now, not what was cleared
        mSnackbar?.dismiss()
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
        val message = if (mTemplate == ScratchPadTemplate.BLANK) "Scratch pad cleared" else "${mTemplate.title} cleared"
        mSnackbar = Snackbar.make(drawView, message, Snackbar.LENGTH_LONG)
            .setAction("Undo") { mDrawView?.undo() }
            .apply { show() }
    }

    private fun share() {
        val context = requireContext().applicationContext
        val image = mDrawView?.render() ?: return
        // In the app's own cache, so sharing works while shared storage is unavailable
        val file = File(context.cacheDir, SHARE_DIR).resolve(SHARE_FILE)
        viewLifecycleOwner.lifecycleScope.launch {
            // The other app reads the file, so it has to be written first
            val written = withContext(sFileDispatcher) {
                try {
                    file.parentFile?.mkdirs()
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
            val uri = FileProvider.getUriForFile(context, ScratchPadFileProvider.AUTHORITY, file)
            val intent = Intent(Intent.ACTION_SEND)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                // Passes the read grant on to the chooser, so it can show the image too
                .apply { clipData = ClipData.newRawUri(null, uri) }
            startActivity(Intent.createChooser(intent, "Share Scratchpad"))
        }
    }

    /**
     * Writes each pad read to its file off the main thread, through a
     * temporary file so it's never seen half written; and once what an image
     * saved before strokes showed has been cleared, deletes that image. Pads
     * that couldn't be read aren't among them, so what's stored stays intact.
     */
    private fun save(): Job? {
        if (mPads.isEmpty()) return null
        val context = requireContext().applicationContext
        val dir = directory() ?: run {
            showToast(context, "Unable to save scratchpad data")
            return null
        }
        val texts = mPads.map { (template, pad) -> template.fileName to pad.save() }
        val blank = mPads[ScratchPadTemplate.BLANK]
        val deleteImage = blank != null && !blank.background
        return sFileScope.launch {
            try {
                for ((name, text) in texts) {
                    val tmp = File(dir, "$name.tmp")
                    tmp.writeText(text)
                    if (!tmp.renameTo(File(dir, name))) throw IOException("Unable to rename $tmp")
                }
                if (deleteImage) File(dir, IMAGE_FILE).delete()
            } catch (_: IOException) {
                showToast(context, "Unable to save scratchpad data")
            }
        }
    }

    /**
     * Reads [template]'s pad, after any save still in progress, such as the
     * one from before a rotation: its strokes and, for the blank pad, an
     * image saved before strokes, as ink.
     */
    private fun load(template: ScratchPadTemplate) {
        val context = requireContext().applicationContext
        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            val restored = withContext(sFileDispatcher) {
                readScratchPad(SystemUtils.getExternalDir(context, DIR_NAME), template) { bytes ->
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { bitmap ->
                        try {
                            FreeHandDrawView.inkOf(bitmap)
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
            if (restored == null) {
                // Still there to draw on and share; it's read again on the next visit
                showToast(context, "Storage is unavailable. This pad won't be saved.")
                mModel.unsaved[template] = ScratchPadStrokes().also(::displayPad)
                return@launch
            }
            val [pad, ink] = restored
            mPads[template] = pad
            if (ink != null) mDrawView?.backgroundInk = ink
            displayPad(pad)
        }
    }

    companion object {
        private const val DIR_NAME = "tmp"
        private const val TEMPLATE_KEY = "scratchpad_template"
        private const val SHARE_DIR = "shared"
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
