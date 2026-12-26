package io.github.tajeswar27544.motodesktop;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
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

/** Builds the taskbar: Apps button, pinned/recent app icons and a clock. */
final class TaskbarBar {

    interface Listener {
        void onApps();

        void onLaunch(String pkg);

        void onBack();

        void onHome();

        void onRecents();
    }

    private static final int MAX_ITEMS = 8;

    private TaskbarBar() {
    }

    static View build(Context context, Listener listener) {
        LinearLayout bar = new LinearLayout(context);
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
        menu.setClickable(true);
        menu.setOnClickListener(v -> {
            TaskbarService.endPeek();
            listener.onApps();
        });
        bar.addView(menu);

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
            icon.setClickable(true);
            icon.setOnClickListener(v -> {
                TaskbarService.endPeek();
                listener.onLaunch(pkg);
            });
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

        bar.addView(navButton(context, "\u25C0", listener::onBack));
        bar.addView(navButton(context, "\u25CF", listener::onHome));
        bar.addView(navButton(context, "\u25A0", listener::onRecents));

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
        button.setClickable(true);
        button.setOnClickListener(v -> {
            TaskbarService.endPeek();
            action.run();
        });
        return button;
    }

    private static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }
}
