package com.elvisgastelum.einklauncher.ui.nomotion

import android.app.ActivityOptions
import android.content.Context

/** Zero-animation options for app launches; pass `.toBundle()` to startActivity. */
fun noAnimationOptions(context: Context): ActivityOptions = ActivityOptions.makeCustomAnimation(context, 0, 0)
