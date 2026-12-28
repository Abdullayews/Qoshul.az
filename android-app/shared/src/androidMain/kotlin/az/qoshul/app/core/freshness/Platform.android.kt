package az.qoshul.app.core.freshness

import android.os.Build

/** Loop 82: actual — Android (source set: androidMain, AGP KMP plugin). */
actual fun platformLabel(): String = "Android ${Build.VERSION.SDK_INT}"
