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
package com.nadmm.airports

import android.app.Application
import android.content.pm.PackageManager
import com.nadmm.airports.about.AppVersion
import com.nadmm.airports.checklists.ChecklistRepository

class Application : Application() {
    internal val checklists by lazy { ChecklistRepository(this) }

    override fun onCreate() {
        super.onCreate()
        // Android can restore a screen in a new process without running the launcher.
        installedVersion = try {
            val info = packageManager.getPackageInfo(packageName, 0)
            AppVersion(info.versionName, info.longVersionCode)
        } catch (_: PackageManager.NameNotFoundException) {
            AppVersion(null, 0)
        }
    }

    companion object {
        internal var installedVersion = AppVersion(null, 0)
            private set
        val version get() = installedVersion.name ?: "xx.yy"
    }
}
