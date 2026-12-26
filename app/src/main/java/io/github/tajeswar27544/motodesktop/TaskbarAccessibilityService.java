package io.github.tajeswar27544.motodesktop;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Optional renderer for the taskbar. Accessibility overlay windows are exempt
 * from the keyguard's non-system overlay hiding, so the taskbar stays visible
 * while the phone is locked.
 */
public class TaskbarAccessibilityService extends AccessibilityService {

    private static TaskbarAccessibilityService instance;

    private WindowManager windowManager;
    private View bar;

    static TaskbarAccessibilityService getInstance() {
        return instance;
    }

    static void hideBarIfShowing() {
        if (instance != null) {
            instance.removeBar();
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
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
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
                TaskbarActions.listener(displayContext, displayId));

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.BOTTOM;
        params.setTitle("Taskbar");

        try {
            wm.addView(view, params);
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
}
