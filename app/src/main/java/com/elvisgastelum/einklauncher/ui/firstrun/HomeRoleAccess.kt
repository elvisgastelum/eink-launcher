package com.elvisgastelum.einklauncher.ui.firstrun

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Access to the system home role, so first run can be tested without a real RoleManager. */
interface HomeRoleAccess {
    /** True when this launcher currently holds the home role. */
    fun isHeld(): Boolean

    /** The system intent that asks for the home role, or null when RoleManager or the role is unavailable. */
    fun requestIntent(): Intent?
}

/** [HomeRoleAccess] backed by the platform RoleManager; any failure reads as "not held" / "no intent". */
class AndroidHomeRoleAccess(private val context: Context) : HomeRoleAccess {
    override fun isHeld(): Boolean = runCatching {
        context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
    }.getOrDefault(false)

    override fun requestIntent(): Intent? = runCatching {
        val manager = context.getSystemService(RoleManager::class.java)
        if (manager.isRoleAvailable(RoleManager.ROLE_HOME)) manager.createRequestRoleIntent(RoleManager.ROLE_HOME) else null
    }.getOrNull()
}

@Composable
fun rememberHomeRoleAccess(): HomeRoleAccess {
    val context = LocalContext.current
    return remember(context) { AndroidHomeRoleAccess(context) }
}
