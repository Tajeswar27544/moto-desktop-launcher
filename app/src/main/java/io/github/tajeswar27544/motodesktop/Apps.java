package io.github.tajeswar27544.motodesktop;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Rect;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class Apps {

    private Apps() {
    }

    static List<ResolveInfo> load(Context context) {
        PackageManager pm = context.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(main, 0);
        resolved.sort((a, b) -> a.loadLabel(pm).toString()
                .compareToIgnoreCase(b.loadLabel(pm).toString()));

        List<ResolveInfo> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ResolveInfo info : resolved) {
            if (seen.add(info.activityInfo.packageName)) {
                result.add(info);
            }
        }
        return result;
    }

    static void launch(Context context, String pkg) {
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) {
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        hideTaskbar(context);
        context.startActivity(intent, windowOptions(context).toBundle());
    }

    private static void hideTaskbar(Context context) {
        TaskbarService.hideTaskbar();
        try {
            Intent service = new Intent(context, TaskbarService.class);
            service.setAction(TaskbarService.ACTION_HIDE);
            if (context instanceof android.app.Activity) {
                android.app.Activity activity = (android.app.Activity) context;
                service.putExtra(TaskbarService.EXTRA_DISPLAY_ID,
                        activity.getWindowManager().getDefaultDisplay().getDisplayId());
            }
            context.startForegroundService(service);
        } catch (Exception ignored) {
            // Best effort; static hidden state already prevents re-show.
        }
    }

    /**
     * Launch options that open an app as a freeform desktop window that leaves
     * room for the taskbar. Falls back to a normal launch if freeform is
     * unsupported (the platform then ignores the bounds).
     */
    static ActivityOptions windowOptions(Context context) {
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int margin = Math.round(48 * dm.density);
        int bottom = Math.max(margin, dm.heightPixels - margin - Math.round(64 * dm.density));
        Rect bounds = new Rect(margin, margin, dm.widthPixels - margin, bottom);
        ActivityOptions options = ActivityOptions.makeBasic();
        options.setLaunchBounds(bounds);
        return options;
    }

    static String label(Context context, String pkg) {
        try {
            PackageManager pm = context.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    static final class Adapter extends BaseAdapter {

        private final Context context;
        private final List<ResolveInfo> apps;

        Adapter(Context context, List<ResolveInfo> apps) {
            this.context = context;
            this.apps = apps;
        }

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
                item = new LinearLayout(context);
                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.CENTER);
                item.setPadding(dp(4), dp(4), dp(4), dp(4));

                ImageView icon = new ImageView(context);
                icon.setId(android.R.id.icon);
                item.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));

                TextView label = new TextView(context);
                label.setId(android.R.id.text1);
                label.setTextColor(Color.WHITE);
                label.setTextSize(11);
                label.setGravity(Gravity.CENTER);
                label.setMaxLines(1);
                label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                item.addView(label, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            ResolveInfo info = apps.get(position);
            ((ImageView) item.findViewById(android.R.id.icon))
                    .setImageDrawable(info.loadIcon(context.getPackageManager()));
            ((TextView) item.findViewById(android.R.id.text1))
                    .setText(info.loadLabel(context.getPackageManager()));
            return item;
        }

        private int dp(int value) {
            return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                    context.getResources().getDisplayMetrics()));
        }
    }
}
