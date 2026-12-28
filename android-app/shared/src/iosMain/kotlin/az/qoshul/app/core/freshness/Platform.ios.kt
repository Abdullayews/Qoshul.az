package az.qoshul.app.core.freshness

import platform.UIKit.UIDevice

/**
 * Loop 82: actual — iOS (intermediate source set: iosMain — cihaz və
 * simulyator eyni kodu bölüşür; iosArm64Main/iosSimulatorArm64Main-a
 * avtomatik düşür, hierarchy template dərsi: "It's okay if some source
 * sets don't have sources").
 */
actual fun platformLabel(): String =
    "${UIDevice.currentDevice.systemName} ${UIDevice.currentDevice.systemVersion}"
