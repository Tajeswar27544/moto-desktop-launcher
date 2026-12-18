package io.github.tajeswar27544.motodesktop;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Desktop-mode home for secondary displays: a taskbar with an app drawer,
 * recently launched apps and a clock. Apps are launched on this display.
 */
public class HomeActivity extends Activity {

    private static final String PREFS = "launcher";
    private static final String KEY_RECENTS = "recents";
    private static final int MAX_TASKBAR_ITEMS = 8;
    private static final int MAX_RECENTS = 12;

    private final List<ResolveInfo> apps = new ArrayList<>();
    private final List<String> recents = new ArrayList<>();

    private LinearLayout taskbar;
    private TextView clock;
    private View drawerContainer;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            if (clock != null) {
                clock.setText(new SimpleDateFormat("HH:mm", Locale.getDefault())
                        .format(new Date()));
            }
            handler.postDelayed(this, 30000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        loadApps();
        loadRecents();
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshTaskbar();
        handler.post(clockTick);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(clockTick);
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (drawerContainer != null && drawerContainer.getVisibility() == View.VISIBLE) {
            drawerContainer.setVisibility(View.GONE);
            return;
        }
        super.onBackPressed();
    }

    private View buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(24, 24, 28));

        drawerContainer = buildDrawer();
        root.addView(drawerContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        taskbar = new LinearLayout(this);
        taskbar.setOrientation(LinearLayout.HORIZONTAL);
        taskbar.setGravity(Gravity.CENTER_VERTICAL);
        taskbar.setPadding(dp(8), dp(4), dp(8), dp(4));
        taskbar.setBackgroundColor(Color.argb(235, 16, 16, 20));
        root.addView(taskbar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(64), Gravity.BOTTOM));

        return root;
    }

    private View buildDrawer() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackgroundColor(Color.argb(248, 20, 20, 24));
        container.setVisibility(View.GONE);

        TextView title = new TextView(this);
        title.setText(R.string.drawer_title);
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(16), dp(12), dp(16), dp(8));
        container.addView(title);

        GridView grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(96));
        grid.setHorizontalSpacing(dp(8));
        grid.setVerticalSpacing(dp(8));
        grid.setPadding(dp(8), dp(8), dp(8), dp(80));
        grid.setClipToPadding(false);
        grid.setAdapter(new AppAdapter());
        grid.setOnItemClickListener((parent, view, position, id) -> {
            launch(apps.get(position).activityInfo.packageName);
            drawerContainer.setVisibility(View.GONE);
        });
        container.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        return container;
    }

    private void refreshTaskbar() {
        if (taskbar == null) {
            return;
        }
        taskbar.removeAllViews();

        TextView menu = new TextView(this);
        menu.setText(R.string.apps_button);
        menu.setTextColor(Color.WHITE);
        menu.setTextSize(14);
        menu.setTypeface(Typeface.DEFAULT_BOLD);
        menu.setPadding(dp(12), dp(8), dp(12), dp(8));
        menu.setOnClickListener(v -> drawerContainer.setVisibility(
                drawerContainer.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        taskbar.addView(menu);

        int shown = 0;
        for (String pkg : recents) {
            if (shown >= MAX_TASKBAR_ITEMS) {
                break;
            }
            ImageView icon = new ImageView(this);
            try {
                icon.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
            } catch (PackageManager.NameNotFoundException e) {
                continue;
            }
            icon.setPadding(dp(6), dp(6), dp(6), dp(6));
            icon.setOnClickListener(v -> launch(pkg));
            taskbar.addView(icon, new LinearLayout.LayoutParams(dp(52), dp(52)));
            shown++;
        }

        View spacer = new View(this);
        taskbar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        clock = new TextView(this);
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(16);
        clock.setPadding(dp(12), 0, dp(8), 0);
        clock.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
        taskbar.addView(clock);
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(main, 0);
        resolved.sort((a, b) -> a.loadLabel(pm).toString()
                .compareToIgnoreCase(b.loadLabel(pm).toString()));

        apps.clear();
        Set<String> seen = new HashSet<>();
        for (ResolveInfo info : resolved) {
            if (seen.add(info.activityInfo.packageName)) {
                apps.add(info);
            }
        }
    }

    private void launch(String pkg) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) {
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        addRecent(pkg);
        startActivity(intent);
    }

    private void addRecent(String pkg) {
        recents.remove(pkg);
        recents.add(0, pkg);
        while (recents.size() > MAX_RECENTS) {
            recents.remove(recents.size() - 1);
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_RECENTS, TextUtils.join(",", recents))
                .apply();
        refreshTaskbar();
    }

    private void loadRecents() {
        String stored = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_RECENTS, "");
        recents.clear();
        if (!TextUtils.isEmpty(stored)) {
            for (String pkg : stored.split(",")) {
                if (!pkg.isEmpty()) {
                    recents.add(pkg);
                }
            }
        }
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    private class AppAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return apps.size();
        }

        @Override
        public Object getItem(int position) {
            return apps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout item = (LinearLayout) convertView;
            if (item == null) {
                item = new LinearLayout(HomeActivity.this);
                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.CENTER);
                item.setPadding(dp(4), dp(4), dp(4), dp(4));

                ImageView icon = new ImageView(HomeActivity.this);
                icon.setId(android.R.id.icon);
                item.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));

                TextView label = new TextView(HomeActivity.this);
                label.setId(android.R.id.text1);
                label.setTextColor(Color.WHITE);
                label.setTextSize(11);
                label.setGravity(Gravity.CENTER);
                label.setMaxLines(1);
                label.setEllipsize(TextUtils.TruncateAt.END);
                item.addView(label, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            ResolveInfo info = apps.get(position);
            ((ImageView) item.findViewById(android.R.id.icon))
                    .setImageDrawable(info.loadIcon(getPackageManager()));
            ((TextView) item.findViewById(android.R.id.text1))
                    .setText(info.loadLabel(getPackageManager()));
            return item;
        }
    }
}
