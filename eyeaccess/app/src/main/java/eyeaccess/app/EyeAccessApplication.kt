package eyeaccess.app

import android.app.Application

/**
 * Creates the [AppContainer] once per process. Open only for the Phase 7 `spike` build, whose
 * application adds the system pointer's host (ADR-046).
 */
open class EyeAccessApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
