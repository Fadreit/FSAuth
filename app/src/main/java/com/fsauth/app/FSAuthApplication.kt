package com.fsauth.app

import android.app.Application
import com.fsauth.app.service.AutoLockController
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class FSAuthApplication : Application() {

    @Inject
    lateinit var autoLockController: AutoLockController

    override fun onCreate() {
        super.onCreate()
        autoLockController.start()
    }
}
