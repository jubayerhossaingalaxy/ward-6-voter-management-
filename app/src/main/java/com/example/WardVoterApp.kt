package com.example

import android.app.Application
import com.example.core.common.AppContainer

/**
 * Application subclass hosting the manual AppContainer.
 * App Check is intentionally initialized in MainActivity.onCreate(savedInstanceState)
 * with the launch Intent per Firebase AI Logic security requirements.
 */
class WardVoterApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
