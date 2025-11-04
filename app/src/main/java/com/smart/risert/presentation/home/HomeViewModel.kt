package com.smart.risert.presentation.home

import android.util.Log
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import com.smart.risert.data.utils.XcpeCleanService

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val xcpeCleanService: XcpeCleanService
) : ViewModel() {
    private var isClearing = false

    init {}

    private val xcpeCleanListener = object : XcpeCleanService.ClearanceResultListener {

        override fun onClearanceSuccess(message: String) {
            Log.d("SMARTIV_LOG_CLEAN", "Success clean: $message")
            isClearing = false
        }

        override fun onClearanceFailure(code: Int, message: String) {
            Log.e("SMARTIV_LOG_CLEAN", "Clean failed (Code $code): $message")
            isClearing = false
        }

        override fun onClearanceError(error: String) {
            Log.e("SMARTIV_LOG_CLEAN", "Failed connection: $error")
            isClearing = false
        }
    }

    fun xcpeOnClean() {
        if (isClearing) return

        isClearing = true

        val packagesToClear = listOf(
            "com.netflix.ninja"
        )

        xcpeCleanService.clearAppData(packagesToClear, xcpeCleanListener)
    }

}