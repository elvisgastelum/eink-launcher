package com.elvisgastelum.einklauncher

import android.content.Context
import com.elvisgastelum.einklauncher.data.DataModule
import com.elvisgastelum.einklauncher.domain.DomainModule
import com.elvisgastelum.einklauncher.eink.EinkModule

/** Manual dependency wiring; no DI framework. */
class AppContainer(val context: Context) {
    val dataModule = DataModule()
    val domainModule = DomainModule()
    val einkModule = EinkModule()
}
