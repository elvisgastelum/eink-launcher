package com.elvisgastelum.einklauncher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.elvisgastelum.einklauncher.ui.LauncherScreen

/** The launcher's single home activity. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LauncherScreen() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home presses while already on top are delivered here (singleTask);
        // later tickets reset to the home page.
    }
}
