package com.elvisgastelum.einklauncher.ui.actions

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.UserManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.nomotion.noAnimationOptions

/** System screens an app's action sheet can open. Both return true when the request was handed to the system. */
interface AppSystemActions {
    /** Opens the system's app details screen for [key]; false, never throws, when that is not possible. */
    fun openAppInfo(key: AppKey): Boolean

    /** Starts the system uninstall confirmation for [key]; false, never throws, when that is not possible. */
    fun uninstall(key: AppKey): Boolean
}

/** [AppSystemActions] backed by [LauncherApps] and the package installer, started without window animation. */
class AndroidAppSystemActions(private val context: Context) : AppSystemActions {
    override fun openAppInfo(key: AppKey): Boolean {
        val component = key.componentName() ?: return false
        return try {
            val user = userFor(key) ?: return false
            val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return false
            launcherApps.startAppDetailsActivity(component, user, null, noAnimationOptions(context).toBundle())
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        } catch (e: IllegalStateException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    override fun uninstall(key: AppKey): Boolean {
        val component = key.componentName() ?: return false
        return try {
            val user = userFor(key) ?: return false
            val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", component.packageName, null))
                .putExtra(Intent.EXTRA_USER, user)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent, noAnimationOptions(context).toBundle())
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        } catch (e: IllegalStateException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    private fun userFor(key: AppKey) =
        context.getSystemService(UserManager::class.java)?.getUserForSerialNumber(key.userSerial)
}

@Composable
fun rememberAppSystemActions(): AppSystemActions {
    val context = LocalContext.current
    return remember(context) { AndroidAppSystemActions(context) }
}
