/*
 * Copyright (C) 2026 Daze Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */
package app.daze.night.playback.audio.bitperfect.usb

internal object UsbVolumeIdentity {
    fun stableKey(serialNumber: String?): String? =
        serialNumber?.trim()?.takeIf { it.isNotEmpty() }?.let { "serial:$it" }
}
