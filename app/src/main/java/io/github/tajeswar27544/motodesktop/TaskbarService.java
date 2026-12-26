package io.github.tajeswar27544.motodesktop;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.IBinder;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/**
 * Foreground service that owns the desktop session and draws the taskbar on a
 * given display. When the accessibility renderer is enabled it is used instead
 * of a normal app overlay, because accessibility overlays survive the keyguard.
 */
public class TaskbarService extends Service {

    static final String EXTRA_DISPLAY_ID = "display_id";
    static final String ACTION_SHOW = "io.github.tajeswar27544.motodesktop.action.SHOW_TASKBAR";
    static final String ACTION_HIDE = "io.github.tajeswar27544.motodesktop.action.HIDE_TASKBAR";

    private static final String CHANNEL_ID = "taskbar";
    private static final int NOTIFICATION_ID = 1;

    private static TaskbarService instance;
    private static boolean hiddenState = false;

    private DisplayManager displayManager;
    private WindowManager windowManager;
    private View bar;
    private int displayId = Display.DEFAULT_DISPLAY;

    private final DisplayManager.DisplayListener displayListener =
            new DisplayManager.DisplayListener() {
                @Override
                public void onDisplayAdded(int id) {
                }

                @Override
                public void onDisplayChanged(int id) {
                }

                @Override
                public void onDisplayRemoved(int id) {
                    if (id == displayId) {
                        stopSelf();
                    }
                }
            };

    /** Re-renders the taskbar, e.g. after the accessibility service changed. */
    static void refreshTaskbar() {
        if (instance != null && !hiddenState) {
            instance.showBar();
        }
    }

    static void showTaskbar() {
        hiddenState = false;
        if (instance != null) {
            instance.showBar();
        }
    }

    static void hideTaskbar() {
        hiddenState = true;
        TaskbarAccessibilityService.hideBarIfShowing();
        if (instance != null) {
            instance.removeBar();
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        displayManager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        displayManager.registerDisplayListener(displayListener, null);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            if (ACTION_HIDE.equals(intent.getAction())) {
                hiddenState = true;
            } else if (ACTION_SHOW.equals(intent.getAction())) {
                hiddenState = false;
            }
            if (intent.hasExtra(EXTRA_DISPLAY_ID)) {
                int id = intent.getIntExtra(EXTRA_DISPLAY_ID, Display.DEFAULT_DISPLAY);
                if (id != displayId) {
                    removeBar();
                    TaskbarAccessibilityService.hideBarIfShowing();
                    displayId = id;
                }
            }
        }
        startForeground(NOTIFICATION_ID, buildNotification());
        if (hiddenState) {
            removeBar();
            TaskbarAccessibilityService.hideBarIfShowing();
        } else {
            showBar();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        instance = null;
        displayManager.unregisterDisplayListener(displayListener);
        removeBar();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void showBar() {
        removeBar();
        TaskbarAccessibilityService.hideBarIfShowing();
        if (hiddenState) {
            return;
        }
        Display display = displayManager.getDisplay(displayId);
        if (display == null) {
            stopSelf();
            return;
        }

        TaskbarAccessibilityService accessibility = TaskbarAccessibilityService.getInstance();
        if (accessibility != null && accessibility.showBar(displayId)) {
            return;
        }

        Context displayContext = createDisplayContext(display);
        windowManager = (WindowManager) displayContext.getSystemService(WINDOW_SERVICE);
        bar = TaskbarBar.build(displayContext,
                TaskbarActions.listener(displayContext, displayId));

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.BOTTOM;
        params.setTitle("Taskbar");

        try {
            windowManager.addView(bar, params);
        } catch (Exception e) {
            bar = null;
            stopSelf();
        }
    }

    private void removeBar() {
        if (bar != null && windowManager != null) {
            try {
                windowManager.removeView(bar);
            } catch (Exception ignored) {
                // already detached
            }
            bar = null;
        }
    }

    private Notification buildNotification() {
        NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID, "Desktop taskbar", NotificationManager.IMPORTANCE_LOW));
        }
        return new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Desktop taskbar")
                .setContentText("Taskbar is running on the desktop display")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setOngoing(true)
                .build();
    }
}
