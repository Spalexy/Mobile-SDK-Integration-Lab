package dev.mobilesdklab.host;

import android.app.ActivityManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/**
 * Test APK only. AndroidX Test already grants this APK REORDER_TASKS;
 * legacy instrumentation itself runs under the Host UID.
 * Pure Java: the standalone test process cannot rely on Host Kotlin runtime.
 */
public final class LegacyTaskReturnService extends Service {
    public static final String RETURN_TASK_ACTION = "dev.mobilesdklab.host.test.action.RETURN_TASK";

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            if (Build.VERSION.SDK_INT < 29 && intent != null
                    && RETURN_TASK_ACTION.equals(intent.getAction())) {
                int taskId = intent.getIntExtra("taskId", -1);
                if (taskId > 0) {
                    getSystemService(ActivityManager.class).moveTaskToFront(taskId, 0);
                }
            }
        } finally {
            stopSelf(startId);
        }
        return START_NOT_STICKY;
    }
}
