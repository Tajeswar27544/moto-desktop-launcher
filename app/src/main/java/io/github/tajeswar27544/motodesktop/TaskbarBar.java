package io.github.tajeswar27544.motodesktop;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Builds the taskbar: Apps button, pinned/recent app icons, nav buttons and a clock. */
final class TaskbarBar {

    interface Listener {
        void onApps();

        void onLaunch(String pkg);

        void onBack();

        void onHome();

        void onRecents();
    }

    interface KeyHandler {
        /** Return true to consume the key before it reaches taskbar buttons. */
        boolean onKey(int keyCode, KeyEvent event);
    }

    private static final int MAX_ITEMS = 8;

    private TaskbarBar() {
    }

    static View build(Context context, Listener listener) {
        return build(context, listener, null);
    }

    static View build(Context context, Listener listener, KeyHandler keyHandler) {
        LinearLayout bar = new BarLayout(context, keyHandler);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4));
        bar.setBackgroundColor(Color.argb(235, 16, 16, 20));
        bar.setElevation(dp(context, 8));

        TextView menu = new TextView(context);
        menu.setText(R.string.apps_button);
        menu.setTextColor(Color.WHITE);
        menu.setTextSize(14);
        menu.setTypeface(Typeface.DEFAULT_BOLD);
        menu.setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8));
        prepareControl(menu, listener::onApps);
        bar.addView(menu);

        bar.addView(navButton(context, "◀", listener::onBack));
        bar.addView(navButton(context, "●", listener::onHome));
        bar.addView(navButton(context, "■", listener::onRecents));

        List<String> items = new ArrayList<>(Recents.pinned(context));
        for (String pkg : Recents.recent(context)) {
            if (!items.contains(pkg)) {
                items.add(pkg);
            }
        }

        int shown = 0;
        for (String pkg : items) {
            if (shown >= MAX_ITEMS) {
                break;
            }
            ImageView icon = new ImageView(context);
            try {
                icon.setImageDrawable(context.getPackageManager().getApplicationIcon(pkg));
            } catch (Exception e) {
                continue;
            }
            icon.setPadding(dp(context, 6), dp(context, 6), dp(context, 6), dp(context, 6));
            prepareControl(icon, () -> listener.onLaunch(pkg));
            icon.setOnLongClickListener(v -> {
                Recents.togglePin(context, pkg);
                Toast.makeText(context,
                        (Recents.isPinned(context, pkg) ? "Pinned " : "Unpinned ")
                                + Apps.label(context, pkg),
                        Toast.LENGTH_SHORT).show();
                return true;
            });
            bar.addView(icon, new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)));
            shown++;
        }

        View spacer = new View(context);
        bar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView clock = new TextView(context);
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(16);
        clock.setPadding(dp(context, 12), 0, dp(context, 8), 0);
        clock.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
        bar.addView(clock);

        return bar;
    }

    private static TextView navButton(Context context, String label, Runnable action) {
        TextView button = new TextView(context);
        button.setText(label);
        button.setTextColor(Color.WHITE);
        button.setTextSize(18);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6));
        prepareControl(button, action);
        return button;
    }

    /** Makes a taskbar control reachable and activatable with D-pad / controller. */
    private static void prepareControl(View view, Runnable action) {
        view.setFocusable(true);
        view.setFocusableInTouchMode(false);
        view.setBackground(focusHighlight(view.getContext()));
        view.setOnClickListener(v -> {
            TaskbarService.endPeek();
            action.run();
        });
        view.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && isConfirmKey(keyCode)) {
                v.performClick();
                return true;
            }
            return false;
        });
    }

    static boolean isConfirmKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_BUTTON_A
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER;
    }

    static Drawable focusHighlight(Context context) {
        StateListDrawable drawable = new StateListDrawable();
        drawable.addState(new int[] { android.R.attr.state_focused, android.R.attr.state_pressed },
                new ColorDrawable(Color.argb(180, 255, 255, 255)));
        drawable.addState(new int[] { android.R.attr.state_focused },
                new ColorDrawable(Color.argb(100, 255, 255, 255)));
        drawable.addState(new int[] { android.R.attr.state_pressed },
                new ColorDrawable(Color.argb(140, 255, 255, 255)));
        drawable.addState(new int[] {}, new ColorDrawable(Color.TRANSPARENT));
        return drawable;
    }

    /** Moves controller/D-pad focus to the first taskbar control. */
    static void focusFirst(View bar) {
        if (bar instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) bar;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.isFocusable()) {
                    child.requestFocus();
                    return;
                }
            }
        }
        bar.requestFocus();
    }

    static boolean containsFocus(View root, View focused) {
        if (focused == null) {
            return false;
        }
        if (focused == root) {
            return true;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsFocus(group.getChildAt(i), focused)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static final class BarLayout extends LinearLayout {
        private final KeyHandler keyHandler;

        BarLayout(Context context, KeyHandler keyHandler) {
            super(context);
            this.keyHandler = keyHandler;
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            if (keyHandler != null && keyHandler.onKey(event.getKeyCode(), event)) {
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }
}
