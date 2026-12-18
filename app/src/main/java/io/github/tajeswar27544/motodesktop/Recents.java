package io.github.tajeswar27544.motodesktop;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Process;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Taskbar data: pinned apps and recent apps. Recents come from UsageStats when
 * the usage-access permission is granted, otherwise from apps this launcher
 * started.
 */
final class Recents {

    private static final String PREFS = "launcher";
    private static final String KEY_RECENTS = "recents";
    private static final String KEY_PINNED = "pinned";
    private static final int MAX_STORED = 12;
    private static final long USAGE_WINDOW_MS = 24 * 60 * 60 * 1000L;

    private Recents() {
    }

    static List<String> pinned(Context context) {
        return read(context, KEY_PINNED);
    }

    static boolean isPinned(Context context, String pkg) {
        return pinned(context).contains(pkg);
    }

    static void togglePin(Context context, String pkg) {
        List<String> pinned = pinned(context);
        if (!pinned.remove(pkg)) {
            pinned.add(0, pkg);
        }
        write(context, KEY_PINNED, pinned);
    }

    static List<String> recent(Context context) {
        if (!hasUsageAccess(context)) {
            return read(context, KEY_RECENTS);
        }
        UsageStatsManager usm =
                (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
        long now = System.currentTimeMillis();
        UsageEvents events = usm.queryEvents(now - USAGE_WINDOW_MS, now);
        UsageEvents.Event event = new UsageEvents.Event();
        Map<String, Long> last = new HashMap<>();
        String self = context.getPackageName();
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            if (event.getEventType() != UsageEvents.Event.ACTIVITY_RESUMED) {
                continue;
            }
            String pkg = event.getPackageName();
            if (pkg == null || pkg.equals(self)) {
                continue;
            }
            last.put(pkg, event.getTimeStamp());
        }
        List<String> result = new ArrayList<>(last.keySet());
        result.sort((a, b) -> Long.compare(last.get(b), last.get(a)));
        return result;
    }

    static void note(Context context, String pkg) {
        List<String> recents = read(context, KEY_RECENTS);
        recents.remove(pkg);
        recents.add(0, pkg);
        while (recents.size() > MAX_STORED) {
            recents.remove(recents.size() - 1);
        }
        write(context, KEY_RECENTS, recents);
    }

    private static boolean hasUsageAccess(Context context) {
        AppOpsManager appOps =
                (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
        int mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), context.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private static List<String> read(Context context, String key) {
        String stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(key, "");
        List<String> result = new ArrayList<>();
        if (!TextUtils.isEmpty(stored)) {
            Collections.addAll(result, stored.split(","));
        }
        return result;
    }

    private static void write(Context context, String key, List<String> values) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(key, TextUtils.join(",", values))
                .apply();
    }
}
