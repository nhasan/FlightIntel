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

package com.nadmm.airports.aeronav

import com.nadmm.airports.ui.DownloadNetwork
import java.time.Instant

internal data class VolumeUsage(val count: Int = 0, val bytes: Long = 0) {
    constructor(files: Map<String, Long>) : this(files.size, files.values.sum())
}

/** Wait for every volume before reporting storage for a collapsed region. */
internal fun ChartRegion.usage(saved: Map<String, VolumeUsage>): VolumeUsage? {
    val checked = volumes.map { saved[it.code] ?: return null }
    return VolumeUsage(checked.sumOf { it.count }, checked.sumOf { it.bytes })
}

internal enum class VolumeInterruption(val message: String?) {
    STOPPED(null),
    OFFLINE("Download interrupted. Reconnect to finish the volume."),
    METERED("Download paused on a metered network."),
    EXPIRED("This cycle expired. Install the new cycle from Downloads."),
    STORAGE("Chart storage is unavailable."),
    FAILED("Some charts couldn’t be downloaded. Retry to finish."),
}

internal fun ProcedureCycle.interruption(network: DownloadNetwork, now: Instant): VolumeInterruption? = when {
    validity(now) == ProcedureValidity.EXPIRED -> VolumeInterruption.EXPIRED
    network == DownloadNetwork.OFFLINE -> VolumeInterruption.OFFLINE
    network == DownloadNetwork.METERED -> VolumeInterruption.METERED
    else -> null
}

internal data class VolumeProgress(
    val code: String, val total: Int, val done: Int = 0, val stopping: Boolean = false,
)

/**
 * Snapshot the missing pages once. Check Stop, the network and expiry before each new transfer.
 * Zero bytes means the transfer failed, null means access to the chart directory was lost.
 */
internal suspend fun ChartVolume.downloadMissing(
    files: Map<String, Long>,
    interruption: () -> VolumeInterruption?,
    download: suspend (String) -> Long?,
    report: (VolumeProgress, VolumeUsage) -> Unit,
): VolumeInterruption? {
    val missing = this.files - files.keys
    var saved = VolumeUsage(files)
    var failures = 0
    var progress = VolumeProgress(code, missing.size)
    report(progress, saved)
    for (name in missing) {
        interruption()?.let { return it }
        val bytes = download(name) ?: return VolumeInterruption.STORAGE
        if (bytes > 0L) {
            saved = VolumeUsage(saved.count + 1, saved.bytes + bytes)
            failures = 0
        } else {
            failures++
        }
        progress = progress.copy(done = progress.done + 1)
        report(progress, saved)
        if (failures >= 3) return VolumeInterruption.FAILED
    }
    return if (saved.count == total) null else VolumeInterruption.FAILED
}
