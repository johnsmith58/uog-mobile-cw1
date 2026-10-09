package com.example.eventmanager

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData

/** Holds upload progress separately from the screen, so rotation does not lose it. */
class CloudUploadViewModel(application: Application) : AndroidViewModel(application) {
    private val uploadInProgress = MutableLiveData(false)
    private val uploadResult = MutableLiveData<Boolean?>(null)
    val uploading: LiveData<Boolean> = uploadInProgress
    val result: LiveData<Boolean?> = uploadResult

    fun startUpload() {
        // Ignore another tap until the current upload finishes.
        if (uploadInProgress.value == true) return
        uploadInProgress.value = true
        CloudSync.uploadAll(getApplication()) { success ->
            uploadInProgress.value = false
            uploadResult.value = success
        }
    }

    fun clearResult() {
        // Show each result message once, even if the user rotates afterwards.
        uploadResult.value = null
    }
}
