package io.github.tajeswar27544.motodesktop;

import android.app.ActivityOptions;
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
 * Foreground service that draws the taskbar as an overlay window on a given
 * display, so it stays visible above full-screen and freeform apps.
 */
public class TaskbarService extends Service {

    static final String EXTRA_DISPLAY_ID = "display_id";

    private static final String CHANNEL_ID = "taskbar";
    private static final int NOTIFICATION_ID = 1;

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

    @Override
    public void onCreate() {
        super.onCreate();
        displayManager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        displayManager.registerDisplayListener(displayListener, null);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.hasExtra(EXTRA_DISPLAY_ID)) {
            int id = intent.getIntExtra(EXTRA_DISPLAY_ID, Display.DEFAULT_DISPLAY);
            if (id != displayId) {
                removeBar();
                displayId = id;
            }
        }
        startForeground(NOTIFICATION_ID, buildNotification());
        showBar();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        displayManager.unregisterDisplayListener(displayListener);
        removeBar();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void showBar() {
        if (bar != null) {
            return;
        }
        Display display = displayManager.getDisplay(displayId);
        if (display == null) {
            stopSelf();
            return;
        }
        Context displayContext = createDisplayContext(display);
        windowManager = (WindowManager) displayContext.getSystemService(WINDOW_SERVICE);

        bar = TaskbarBar.build(displayContext, new TaskbarBar.Listener() {
            @Override
            public void onApps() {
                openDrawer();
            }

            @Override
            public void onLaunch(String pkg) {
                launch(pkg);
            }
        });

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

    private void openDrawer() {
        Intent intent = new Intent(this, AppDrawerActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        ActivityOptions options = ActivityOptions.makeBasic();
        options.setLaunchDisplayId(displayId);
        startActivity(intent, options.toBundle());
    }

    private void launch(String pkg) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) {
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Recents.note(this, pkg);
        ActivityOptions options = ActivityOptions.makeBasic();
        options.setLaunchDisplayId(displayId);
        startActivity(intent, options.toBundle());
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
