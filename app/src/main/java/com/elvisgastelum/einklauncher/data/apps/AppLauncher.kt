package com.elvisgastelum.einklauncher.data.apps

import android.content.ActivityNotFoundException
import android.content.Context
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.ui.nomotion.noAnimationOptions

/** Opens apps from home, list and search without a window animation (e-ink). */
class AppLauncher(private val starter: MainActivityStarter) {
    /**
     * Launches [entry] in its own profile with [noAnimationOptions]. Returns true when the launch
     * was requested; the platform may still drop it silently (e.g. a profile this launcher cannot
     * access) or show the unlock or "turn on work apps" screen instead. Returns false, never throws,
     * when the component key is malformed, the profile is gone or disabled, the activity vanished
     * or the launch is not permitted.
     */
    fun launch(context: Context, entry: AppEntry): Boolean {
        val component = entry.key.componentName() ?: return false
        val options = noAnimationOptions(context).toBundle()
        return try {
            starter.startMainActivity(component, entry.key.userSerial, options)
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        } catch (e: IllegalStateException) {
            // Thrown for a disabled profile.
            false
        } catch (e: IllegalArgumentException) {
            false
        }
    }
}
