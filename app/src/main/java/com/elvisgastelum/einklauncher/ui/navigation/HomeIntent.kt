package com.elvisgastelum.einklauncher.ui.navigation

import android.content.Intent

/** True for the intent the system sends when the user presses Home while the launcher is on top. */
fun Intent.isHomeIntent(): Boolean = action == Intent.ACTION_MAIN && hasCategory(Intent.CATEGORY_HOME)
