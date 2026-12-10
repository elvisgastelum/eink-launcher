package com.elvisgastelum.einklauncher.data.apps

import android.content.ComponentName
import android.os.Bundle

/** The LauncherApps.startMainActivity slice, keyed by user serial; tests fake it (see LauncherAppsSource for why). */
interface MainActivityStarter {
    /**
     * Starts [component] in the profile [userSerial]. Returns false when that profile no longer
     * exists; true means the launch was requested, not that it happened. May throw
     * ActivityNotFoundException (activity gone), SecurityException (component missing, disabled or
     * not permitted), IllegalStateException (profile disabled) or IllegalArgumentException.
     */
    fun startMainActivity(component: ComponentName, userSerial: Long, options: Bundle?): Boolean
}
