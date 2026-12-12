package com.elvisgastelum.einklauncher.ui.haptics

/** A fake [Haptics] for tests: records each feedback constant performed, in order, instead of vibrating. */
class RecordingHaptics : Haptics {
    val performed = mutableListOf<Int>()

    override fun perform(feedbackConstant: Int) {
        performed += feedbackConstant
    }
}
