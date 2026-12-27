package io.github.tajeswar27544.motodesktop;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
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

    private static final long PEEK_CURSOR_LEAVE_HIDE_MS = 400;
    private static final long PEEK_CONTROLLER_IDLE_HIDE_MS = 1500;
    private static final long BACK_AFTER_HIDE_MS = 60;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable revealRunnable = this::revealFromHotspot;
    private final Runnable hidePeekRunnable = TaskbarService::endPeek;
    private final Runnable backRunnable = TaskbarAccessibilityService::back;
    private boolean revealScheduled = false;
    private boolean peeking = false;
    private boolean peekCursorInside = false;
    private boolean peekFocusInside = false;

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
    static void refreshTaskbar() {
        if (instance == null) {
            return;
        }
        instance.applyVisibility();
    }

    static void showTaskbar() {
        hiddenState = false;
        if (instance != null) {
            instance.clearPeekState();
            instance.applyVisibility();
        } else {
            TaskbarAccessibilityService.hideHotspotIfShowing();
        }
    }

    static void hideTaskbar() {
        hiddenState = true;
        if (instance != null) {
            instance.clearPeekState();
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
        if (!hiddenState) {
            return;
        }
        if (instance != null) {
            instance.clearPeekState();
            instance.applyVisibility();
            return;
        }
        TaskbarAccessibilityService.hideBarIfShowing();
        TaskbarAccessibilityService.showHotspotIfHidden(Display.DEFAULT_DISPLAY);
    }

    /** Tracks whether the cursor/touch is on the peeked taskbar. */
    static boolean peekHoverChanged(boolean inside) {
        if (instance == null) {
            return false;
        }
        instance.handler.removeCallbacks(instance.hidePeekRunnable);
        instance.peekCursorInside = inside;
        if (!inside) {
            instance.schedulePeekHide();
        }
        return true;
    }

    /** Tracks whether controller/D-pad focus is on the peeked taskbar. */
    static boolean peekFocusChanged(boolean inside) {
        if (instance == null) {
            return false;
        }
        instance.peekFocusInside = inside;
        if (inside) {
            instance.handler.removeCallbacks(instance.hidePeekRunnable);
        } else {
            instance.schedulePeekHide();
        }
        return true;
    }

    /** Extends the peek briefly on controller input when focus/cursor is elsewhere. */
    static void peekControllerInput() {
        if (instance == null) {
            return;
        }
        TaskbarService service = instance;
        service.handler.removeCallbacks(service.hidePeekRunnable);
        service.handler.postDelayed(() -> {
            if (service.peeking && !service.peekCursorInside && !service.peekFocusInside) {
                endPeek();
            }
        }, PEEK_CONTROLLER_IDLE_HIDE_MS);
    }

    /** Key events dispatched to a focused peeked taskbar. */
    static boolean onPeekKey(int keyCode, KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) {
            return false;
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_BUTTON_B:
                endPeek();
                postBack();
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                endPeek();
                return true;
            default:
                peekControllerInput();
                return false;
        }
    }

    /** Sends Back after a peeked bar is removed so the app regains focus first. */
    static void postBack() {
        if (instance != null) {
            instance.handler.removeCallbacks(instance.backRunnable);
            instance.handler.postDelayed(instance.backRunnable, BACK_AFTER_HIDE_MS);
        } else {
            TaskbarAccessibilityService.back();
        }
    }

    /** Called by the accessibility service for controller/D-pad key events. */
    static void onControllerKey(KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN || !hiddenState) {
            return;
        }
        int source = event.getSource();
        if ((source & (InputDevice.SOURCE_GAMEPAD | InputDevice.SOURCE_DPAD
                | InputDevice.SOURCE_JOYSTICK)) == 0) {
            return;
        }
        if (instance != null && instance.peeking) {
            peekControllerInput();
            return;
        }
        int keyCode = event.getKeyCode();
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                || keyCode == KeyEvent.KEYCODE_BUTTON_A
                || keyCode == KeyEvent.KEYCODE_BUTTON_START
                || keyCode == KeyEvent.KEYCODE_BUTTON_SELECT
                || keyCode == KeyEvent.KEYCODE_BUTTON_MODE) {
            peekTaskbar();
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
        handler.removeCallbacks(hidePeekRunnable);
        handler.removeCallbacks(backRunnable);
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
            clearPeekState();
            removeHotspot();
            TaskbarAccessibilityService.hideHotspotIfShowing();
            showBar();
        }
    }

    private void clearPeekState() {
        handler.removeCallbacks(hidePeekRunnable);
        peeking = false;
        peekCursorInside = false;
        peekFocusInside = false;
    }

    private void showPeekBar() {
        removeHotspot();
        handler.removeCallbacks(hidePeekRunnable);
        peekCursorInside = true;
        peekFocusInside = false;
        showBar(true);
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
        if (accessibility != null) {
            boolean shown = peekMode ? accessibility.showPeekBar(displayId) : accessibility.showBar(displayId);
            if (shown) {
                return;
            }
        }

        Context displayContext = createDisplayContext(display);
        windowManager = (WindowManager) displayContext.getSystemService(WINDOW_SERVICE);
        bar = TaskbarBar.build(displayContext,
                TaskbarActions.listener(displayContext, displayId),
                peekMode ? TaskbarService::onPeekKey : null);

        // A peeked bar is focusable so D-pad / gamepad can navigate it.
        int flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        if (!peekMode) {
            flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        } else {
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
            bar.setOnClickListener(v -> endPeek());
            bar.setOnHoverListener((v, event) -> {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_HOVER_ENTER:
                    case MotionEvent.ACTION_HOVER_MOVE:
                        peekHoverChanged(true);
                        return true;
                    case MotionEvent.ACTION_HOVER_EXIT:
                        peekHoverChanged(false);
                        return true;
                    default:
                        return false;
                }
            });
            bar.setOnTouchListener((v, event) -> {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_OUTSIDE:
                        endPeek();
                        return true;
                    case MotionEvent.ACTION_DOWN:
                        // Touch on the bar keeps it visible.
                        peekHoverChanged(true);
                        return false;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        peekHoverChanged(false);
                        return false;
                    default:
                        return false;
                }
            });
            bar.getViewTreeObserver().addOnGlobalFocusChangeListener(
                    (oldFocus, newFocus) ->
                            peekFocusChanged(TaskbarBar.containsFocus(bar, newFocus)));
        }

        try {
            windowManager.addView(bar, params);
            if (peekMode) {
                TaskbarBar.focusFirst(bar);
            }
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
        view.setBackgroundColor(Color.TRANSPARENT); // invisible reveal hotspot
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

    private void schedulePeekHide() {
        handler.removeCallbacks(hidePeekRunnable);
        handler.postDelayed(() -> {
            if (peeking && !peekCursorInside && !peekFocusInside) {
                endPeek();
            }
        }, PEEK_CURSOR_LEAVE_HIDE_MS);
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
