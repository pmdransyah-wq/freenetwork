package com.freenetwork.app

/** Ditulis oleh service, dibaca berkala oleh UI. */
object VpnState {
    enum class Phase { OFF, CONNECTING, ON }
    @Volatile var phase = Phase.OFF
    @Volatile var text = "Tidak terhubung"
    @Volatile var since = 0L

    fun set(p: Phase, message: String) {
        if (p == Phase.ON && phase != Phase.ON) since = System.currentTimeMillis()
        phase = p
        text = message
        AppLog.add(message)
    }
}
