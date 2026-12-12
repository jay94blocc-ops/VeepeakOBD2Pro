package com.veepeak.obd2pro.ui.adaptive

import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowLayoutInfo

/**
 * Foldable posture abstraction for Samsung Galaxy Z Fold series (including Z Fold 8 Ultra)
 * and other large-screen Android devices.
 */
sealed interface DevicePosture {
    data object Normal : DevicePosture
    data class BookPosture(val hingeBoundsWidthPx: Int) : DevicePosture
    data class TabletopPosture(val hingeBoundsHeightPx: Int) : DevicePosture
}

fun WindowLayoutInfo.toDevicePosture(): DevicePosture {
    val foldingFeature = displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
        ?: return DevicePosture.Normal

    return when {
        foldingFeature.state == FoldingFeature.State.HALF_OPENED &&
            foldingFeature.orientation == FoldingFeature.Orientation.HORIZONTAL -> {
            DevicePosture.TabletopPosture(foldingFeature.bounds.height())
        }

        foldingFeature.isSeparating &&
            foldingFeature.orientation == FoldingFeature.Orientation.VERTICAL -> {
            DevicePosture.BookPosture(foldingFeature.bounds.width())
        }

        else -> DevicePosture.Normal
    }
}
