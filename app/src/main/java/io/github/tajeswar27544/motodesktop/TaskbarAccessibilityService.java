package io.github.tajeswar27544.motodesktop;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Optional renderer for the taskbar. Accessibility overlay windows are exempt
 * from the keyguard's non-system overlay hiding, so the taskbar stays visible
 * while the phone is locked.
 */
public class TaskbarAccessibilityService extends AccessibilityService {

    private static final long HOTSPOT_DELAY_MS = 1000;
    private static final int HOTSPOT_DP = 48;
    private static final long PEEK_CURSOR_LEAVE_HIDE_MS = 400;

    private static TaskbarAccessibilityService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable revealRunnable = this::revealFromHotspot;
    private final Runnable hidePeekRunnable = TaskbarService::endPeek;
    private boolean revealScheduled = false;

    private WindowManager windowManager;
    private WindowManager hotspotWindowManager;
    private View bar;
    private View hotspot;
    private int displayId = Display.DEFAULT_DISPLAY;

    static TaskbarAccessibilityService getInstance() {
        return instance;
    }

    static void hideBarIfShowing() {
        if (instance != null) {
            instance.removeBar();
        }
    }

    static void showHotspotIfHidden(int displayId) {
        if (instance != null) {
            instance.displayId = displayId;
            instance.showHotspot();
        }
    }

    static void hideHotspotIfShowing() {
        if (instance != null) {
            instance.removeHotspot();
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        TaskbarService.refreshTaskbar();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public boolean onKeyEvent(KeyEvent event) {
        // Observe controller/D-pad keys without consuming them, so apps and
        // our own focused taskbar still receive the key normally.
        TaskbarService.onControllerKey(event);
        return false;
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(revealRunnable);
        handler.removeCallbacks(hidePeekRunnable);
        removeHotspot();
        removeBar();
        instance = null;
        TaskbarService.refreshTaskbar();
        super.onDestroy();
    }

    /**
     * Shows the taskbar on the given display. Returns false if it could not be
     * added, so the caller can fall back to a normal app overlay.
     */
    boolean showBar(int displayId) {
        return showBar(displayId, false);
    }

    boolean showPeekBar(int displayId) {
        return showBar(displayId, true);
    }

    private boolean showBar(int displayId, boolean peekMode) {
        this.displayId = displayId;
        removeHotspot();
        removeBar();
        DisplayManager displayManager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        Display display = displayManager.getDisplay(displayId);
        if (display == null) {
            return false;
        }

        // AccessibilityContext carries the accessibility overlay token for
        // this display.
        Context displayContext = createDisplayContext(display);
        WindowManager wm = (WindowManager) displayContext.getSystemService(WINDOW_SERVICE);
        View view = TaskbarBar.build(displayContext,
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
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.BOTTOM;
        params.setTitle("Taskbar");

        if (peekMode) {
            view.setOnClickListener(v -> TaskbarService.endPeek());
            view.setOnHoverListener((v, event) -> {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_HOVER_ENTER:
                    case MotionEvent.ACTION_HOVER_MOVE:
                        updatePeekHover(true);
                        return true;
                    case MotionEvent.ACTION_HOVER_EXIT:
                        updatePeekHover(false);
                        return true;
                    default:
                        return false;
                }
            });
            view.setOnTouchListener((v, event) -> {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_OUTSIDE:
                        TaskbarService.endPeek();
                        return true;
                    case MotionEvent.ACTION_DOWN:
                        updatePeekHover(true);
                        return false;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        updatePeekHover(false);
                        return false;
                    default:
                        return false;
                }
            });
            view.getViewTreeObserver().addOnGlobalFocusChangeListener(
                    (oldFocus, newFocus) -> updatePeekFocus(
                            TaskbarBar.containsFocus(view, newFocus)));
        }

        try {
            wm.addView(view, params);
            if (peekMode) {
                TaskbarBar.focusFirst(view);
            }
        } catch (Exception e) {
            return false;
        }
        windowManager = wm;
        bar = view;
        return true;
    }

    private void removeBar() {
        if (bar != null && windowManager != null) {
            try {
                windowManager.removeView(bar);
            } catch (Exception ignored) {
                // already detached
            }
        }
        bar = null;
        windowManager = null;
    }

    private void showHotspot() {
        if (hotspot != null) {
            return;
        }
        DisplayManager displayManager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        Display display = displayManager.getDisplay(displayId);
        if (display == null) {
            return;
        }
        Context displayContext = createDisplayContext(display);
        WindowManager wm = (WindowManager) displayContext.getSystemService(WINDOW_SERVICE);

        View view = new View(displayContext);
        view.setBackgroundColor(0x01000000);
        view.setFocusable(true);
        view.setFocusableInTouchMode(false);
        view.setBackground(TaskbarBar.focusHighlight(displayContext));
        view.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN
                    && TaskbarBar.isConfirmKey(keyCode)) {
                TaskbarService.peekTaskbar();
                return true;
            }
            return false;
        });
        view.setOnHoverListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_HOVER_ENTER:
                    scheduleReveal();
                    return true;
                case MotionEvent.ACTION_HOVER_MOVE:
                    if (!revealScheduled) scheduleReveal();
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
                    if (!revealScheduled) scheduleReveal();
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

        int size = Math.round(displayContext.getResources().getDisplayMetrics().density * HOTSPOT_DP);
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                size,
                size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.BOTTOM | Gravity.START;
        params.setTitle("TaskbarHotspot");

        try {
            wm.addView(view, params);
            hotspot = view;
            hotspotWindowManager = wm;
        } catch (Exception ignored) {
            hotspot = null;
            hotspotWindowManager = null;
        }
    }

    private void updatePeekHover(boolean inside) {
        if (TaskbarService.peekHoverChanged(inside)) {
            return;
        }
        // Fallback if the foreground service is not running.
        handler.removeCallbacks(hidePeekRunnable);
        if (!inside) {
            handler.postDelayed(hidePeekRunnable, PEEK_CURSOR_LEAVE_HIDE_MS);
        }
    }

    private void updatePeekFocus(boolean inside) {
        if (TaskbarService.peekFocusChanged(inside)) {
            return;
        }
        if (inside) {
            handler.removeCallbacks(hidePeekRunnable);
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
        hotspotWindowManager = null;
    }

    static boolean peekIfAvailable(int displayId) {
        if (instance == null) {
            return false;
        }
        return instance.showPeekBar(displayId);
    }

    static boolean canNavigate() {
        return instance != null;
    }

    static boolean back() {
        return instance != null && instance.performGlobalAction(GLOBAL_ACTION_BACK);
    }

    static boolean homeAction() {
        return instance != null && instance.performGlobalAction(GLOBAL_ACTION_HOME);
    }

    static boolean recents() {
        return instance != null && instance.performGlobalAction(GLOBAL_ACTION_RECENTS);
    }

    private void scheduleReveal() {
        if (revealScheduled) return;
        revealScheduled = true;
        handler.postDelayed(revealRunnable, HOTSPOT_DELAY_MS);
    }

    private void cancelReveal() {
        revealScheduled = false;
        handler.removeCallbacks(revealRunnable);
    }

    private void revealFromHotspot() {
        revealScheduled = false;
        TaskbarService.peekTaskbar();
    }
}
