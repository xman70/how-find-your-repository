package eyeaccess.spike.cameraprobe

/**
 * What the probe knows, in memory only and for this process's lifetime (ADR-045): whether its
 * accessibility service is connected, whether its keyboard is shown, and the keyboard's own
 * camera measurement. Nothing is stored.
 */
internal object ProbeResults {
    @Volatile
    var serviceConnected = false

    @Volatile
    var keyboardShown = false

    /** The keyboard's measurement line ([FrameProbe]), or null while none has finished. */
    @Volatile
    var keyboardResult: String? = null

    fun status(): String = "service=$serviceConnected keyboardShown=$keyboardShown"
}
