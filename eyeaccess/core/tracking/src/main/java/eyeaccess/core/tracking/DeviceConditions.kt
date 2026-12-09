package eyeaccess.core.tracking

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import eyeaccess.core.model.ThermalLevel
import java.util.concurrent.Executor

/**
 * Reports the device's thermal status (API 29 and later; ARCHITECTURE §18 "Thermal status
 * listener"). On API 28 the platform has no thermal status, so [current] is null and frame
 * pacing does not change.
 */
internal class ThermalWatcher(context: Context) {
    private val powerManager = context.getSystemService(PowerManager::class.java)
    private var listener: Any? = null

    /** The current level, or null where the platform does not report it. */
    fun current(): ThermalLevel? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            thermalLevelOf(powerManager.currentThermalStatus)
        } else {
            null
        }

    /** Calls [onChange] on [executor] whenever the thermal status changes. */
    fun start(executor: Executor, onChange: (ThermalLevel) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null && listener == null) {
            listener = Api29.addListener(powerManager, executor, onChange)
        }
    }

    fun stop() {
        val registered = listener ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            Api29.removeListener(powerManager, registered)
        }
        listener = null
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private object Api29 {
        fun addListener(powerManager: PowerManager, executor: Executor, onChange: (ThermalLevel) -> Unit): Any {
            val listener = PowerManager.OnThermalStatusChangedListener { status -> onChange(thermalLevelOf(status)) }
            powerManager.addThermalStatusListener(executor, listener)
            return listener
        }

        fun removeListener(powerManager: PowerManager, listener: Any) {
            powerManager.removeThermalStatusListener(listener as PowerManager.OnThermalStatusChangedListener)
        }
    }
}

/** Battery level in percent, or null when the device does not report it. */
internal fun batteryPercent(context: Context): Int? {
    val batteryManager = context.getSystemService(BatteryManager::class.java) ?: return null
    return batteryPercentOf(batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY))
}
