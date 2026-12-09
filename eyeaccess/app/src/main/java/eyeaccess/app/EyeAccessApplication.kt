package eyeaccess.app

import android.app.Application

/** Creates the [AppContainer] once per process. */
class EyeAccessApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
