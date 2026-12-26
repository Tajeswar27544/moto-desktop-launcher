package io.github.tajeswar27544.motodesktop;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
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
    private static final long HOTSPOT_DELAY_MS = 1000;
    private static final int HOTSPOT_DP = 48;

    private static TaskbarService instance;
    private static boolean hiddenState = false;

    private static final long PEEK_AUTO_HIDE_MS = 4000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable revealRunnable = this::revealFromHotspot;
    private final Runnable autoHidePeekRunnable = this::endPeek;
    private boolean revealScheduled = false;
    private boolean peeking = false;

    private DisplayManager displayManager;
    private WindowManager windowManager;
    private WindowManager hotspotWindowManager;
    private View bar;
    private View hotspot;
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
    /** Re-renders the taskbar, e.g. after the accessibility service changed. */
    static void refreshTaskbar() {
        if (instance == null) {
            return;
        }
        instance.applyVisibility();
    }

    static void showTaskbar() {
        hiddenState = false;
        if (instance != null) {
            instance.peeking = false;
            instance.applyVisibility();
        } else {
            TaskbarAccessibilityService.hideHotspotIfShowing();
        }
    }

    static void hideTaskbar() {
        hiddenState = true;
        if (instance != null) {
            instance.peeking = false;
            instance.applyVisibility();
        } else {
            TaskbarAccessibilityService.hideBarIfShowing();
            TaskbarAccessibilityService.showHotspotIfHidden(Display.DEFAULT_DISPLAY);
        }
    }

    static void peekTaskbar() {
        if (!hiddenState) {
            return;
        }
        if (instance != null) {
            instance.peeking = true;
            instance.showPeekBar();
        }
    }

    static void endPeek() {
        TaskbarAccessibilityService.endPeekIfAvailable();
        if (instance != null) {
            instance.handler.removeCallbacks(instance.autoHidePeekRunnable);
            if (instance.peeking) {
                instance.peeking = false;
                instance.applyVisibility();
                return;
            }
        }
        TaskbarAccessibilityService.hideBarIfShowing();
        if (hiddenState) {
            if (instance != null) {
                instance.applyVisibility();
            } else {
                TaskbarAccessibilityService.showHotspotIfHidden(Display.DEFAULT_DISPLAY);
            }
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
        applyVisibility();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        instance = null;
        handler.removeCallbacks(revealRunnable);
        handler.removeCallbacks(autoHidePeekRunnable);
        displayManager.unregisterDisplayListener(displayListener);
        removeHotspot();
        removeBar();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void applyVisibility() {
        if (hiddenState) {
            removeBar();
            TaskbarAccessibilityService.hideBarIfShowing();
            if (TaskbarAccessibilityService.getInstance() != null) {
                removeHotspot();
                TaskbarAccessibilityService.showHotspotIfHidden(displayId);
            } else {
                TaskbarAccessibilityService.hideHotspotIfShowing();
                showHotspot();
            }
        } else {
            peeking = false;
            removeHotspot();
            TaskbarAccessibilityService.hideHotspotIfShowing();
            showBar();
        }
    }

    private void showPeekBar() {
        removeHotspot();
        TaskbarAccessibilityService accessibility = TaskbarAccessibilityService.getInstance();
        if (accessibility != null && accessibility.showPeekBar(displayId)) {
            removeBar();
            return;
        }
        showBar(true);
        handler.removeCallbacks(autoHidePeekRunnable);
        handler.postDelayed(autoHidePeekRunnable, PEEK_AUTO_HIDE_MS);
    }

    private void showBar() {
        showBar(false);
    }

    private void showBar(boolean peekMode) {
        removeBar();
        TaskbarAccessibilityService.hideBarIfShowing();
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

        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        if (peekMode) {
            flags |= WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        }
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.BOTTOM;
        params.setTitle("Taskbar");

        if (peekMode) {
            bar.setOnTouchListener((v, event) -> {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_OUTSIDE:
                        endPeek();
                        return true;
                    case MotionEvent.ACTION_DOWN:
                    case MotionEvent.ACTION_MOVE:
                    case MotionEvent.ACTION_HOVER_MOVE:
                        handler.removeCallbacks(autoHidePeekRunnable);
                        handler.postDelayed(autoHidePeekRunnable, PEEK_AUTO_HIDE_MS);
                        return false;
                    case MotionEvent.ACTION_UP:
                        // Tap on taskbar background/empty space dismisses peek.
                        v.performClick();
                        endPeek();
                        return true;
                    default:
                        return false;
                }
            });
        }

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

    private void showHotspot() {
        if (hotspot != null) {
            return;
        }
        Display display = displayManager.getDisplay(displayId);
        if (display == null) {
            return;
        }
        Context displayContext = createDisplayContext(display);
        hotspotWindowManager = (WindowManager) displayContext.getSystemService(WINDOW_SERVICE);

        View view = new View(displayContext);
        view.setBackgroundColor(0x01000000); // almost transparent but present
        view.setOnHoverListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_HOVER_ENTER:
                    scheduleReveal();
                    return true;
                case MotionEvent.ACTION_HOVER_MOVE:
                    if (!revealScheduled) {
                        scheduleReveal();
                    }
                    return true;
                case MotionEvent.ACTION_HOVER_EXIT:
                case MotionEvent.ACTION_CANCEL:
                    cancelReveal();
                    return true;
                default:
                    return false;
            }
        });
        view.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    scheduleReveal();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!revealScheduled) {
                        scheduleReveal();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                case MotionEvent.ACTION_OUTSIDE:
                    cancelReveal();
                    return true;
                default:
                    return false;
            }
        });

        int size = dp(displayContext, HOTSPOT_DP);
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                size,
                size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.BOTTOM | Gravity.START;
        params.setTitle("TaskbarHotspot");

        try {
            hotspotWindowManager.addView(view, params);
            hotspot = view;
        } catch (Exception ignored) {
            hotspot = null;
        }
    }

    private void removeHotspot() {
        cancelReveal();
        if (hotspot != null && hotspotWindowManager != null) {
            try {
                hotspotWindowManager.removeView(hotspot);
            } catch (Exception ignored) {
                // already detached
            }
        }
        hotspot = null;
    }

    private void scheduleReveal() {
        if (revealScheduled) {
            return;
        }
        revealScheduled = true;
        handler.postDelayed(revealRunnable, HOTSPOT_DELAY_MS);
    }

    private void cancelReveal() {
        revealScheduled = false;
        handler.removeCallbacks(revealRunnable);
    }

    private void revealFromHotspot() {
        revealScheduled = false;
        if (!hiddenState) {
            return;
        }
        peekTaskbar();
    }

    private static int dp(Context context, int value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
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
