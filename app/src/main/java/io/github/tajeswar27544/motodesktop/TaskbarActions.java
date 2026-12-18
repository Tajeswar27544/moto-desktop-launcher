package io.github.tajeswar27544.motodesktop;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;

/** Taskbar actions shared by the overlay and accessibility renderers. */
final class TaskbarActions {

    private TaskbarActions() {
    }

    static TaskbarBar.Listener listener(Context context, int displayId) {
        return new TaskbarBar.Listener() {
            @Override
            public void onApps() {
                openDrawer(context, displayId);
            }

            @Override
            public void onLaunch(String pkg) {
                launch(context, displayId, pkg);
            }
        };
    }

    static void openDrawer(Context context, int displayId) {
        Intent intent = new Intent(context, AppDrawerActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        ActivityOptions options = ActivityOptions.makeBasic();
        options.setLaunchDisplayId(displayId);
        context.startActivity(intent, options.toBundle());
    }

    static void launch(Context context, int displayId, String pkg) {
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) {
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Recents.note(context, pkg);
        ActivityOptions options = Apps.windowOptions(context);
        options.setLaunchDisplayId(displayId);
        context.startActivity(intent, options.toBundle());
    }
}
