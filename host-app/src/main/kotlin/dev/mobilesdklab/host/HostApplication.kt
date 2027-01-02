package dev.mobilesdklab.host

import android.app.Activity
import android.app.Application

/** Owns the single in-process integration state shared by every Host Activity. */
internal class HostApplication : Application() {
    val integration: MobileIntegration by lazy { MobileIntegration() }

    private val activities = mutableSetOf<Activity>()

    fun attach(activity: Activity) {
        activities.add(activity)
    }

    fun detach(activity: Activity) {
        activities.remove(activity)
        if (activities.isEmpty() && !activity.isChangingConfigurations) {
            integration.releaseTransientState()
        }
    }
}
