package com.veepeak.obd2pro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.WindowInfoTracker
import com.veepeak.obd2pro.ui.VeepeakApp
import com.veepeak.obd2pro.ui.adaptive.DevicePosture
import com.veepeak.obd2pro.ui.adaptive.toDevicePosture
import com.veepeak.obd2pro.ui.theme.VeepeakOBD2ProTheme
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val postureFlow = WindowInfoTracker.getOrCreate(this)
            .windowLayoutInfo(this)
            .map { it.toDevicePosture() }

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val devicePosture by postureFlow.collectAsStateWithLifecycle(
                initialValue = DevicePosture.Normal
            )

            VeepeakOBD2ProTheme {
                VeepeakApp(
                    widthSizeClass = windowSizeClass.widthSizeClass,
                    devicePosture = devicePosture
                )
            }
        }
    }
}
