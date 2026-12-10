package com.elvisgastelum.einklauncher.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.elvisgastelum.einklauncher.R

/** Home screen placeholder: high-contrast text on white, no animations. */
@Composable
fun LauncherScreen() {
    Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
        Text(text = stringResource(R.string.app_name), color = Color.Black)
    }
}
