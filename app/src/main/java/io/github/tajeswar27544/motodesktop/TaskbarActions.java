package io.github.tajeswar27544.motodesktop;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** Taskbar actions shared by the overlay and accessibility renderers. */
final class TaskbarActions {

    private TaskbarActions() {
    }

    static TaskbarBar.Listener listener(Context context, int displayId) {
        return new TaskbarBar.Listener() {
            @Override
            public void onApps() {
                toggleDrawer(context, displayId);
            }

            @Override
            public void onLaunch(String pkg) {
                launch(context, displayId, pkg);
            }

            @Override
            public void onBack() {
                AppDrawerActivity drawer = AppDrawerActivity.getInstance();
                if (drawer != null) {
                    drawer.finish();
                    return;
                }
                if (TaskbarAccessibilityService.canNavigate()) {
                    // Wait for the peeked bar/hotspot to be removed so the
                    // foreground app regains window focus before Back is sent.
                    TaskbarService.postBack();
                    return;
                }
                if (context instanceof android.app.Activity) {
                    ((android.app.Activity) context).onBackPressed();
                    return;
                }
                notifyNeedsAccessibility(context, "Back");
            }

            @Override
            public void onHome() {
                AppDrawerActivity drawer = AppDrawerActivity.getInstance();
                if (drawer != null) {
                    drawer.finish();
                }
                Intent intent = new Intent(context, HomeActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                ActivityOptions options = ActivityOptions.makeBasic();
                options.setLaunchDisplayId(displayId);
                try {
                    showTaskbar(context, displayId);
                    context.startActivity(intent, options.toBundle());
                } catch (Exception e) {
                    if (!TaskbarAccessibilityService.homeAction()) {
                        notifyNeedsAccessibility(context, "Home");
                    }
                }
            }

            @Override
            public void onRecents() {
                if (TaskbarAccessibilityService.recents()) {
                    return;
                }
                notifyNeedsAccessibility(context, "Recents");
            }
        };
    }

    /** Opens the drawer, or closes it when it is the active screen. */
    static void toggleDrawer(Context context, int displayId) {
        AppDrawerActivity drawer = AppDrawerActivity.getInstance();
        if (drawer != null && drawer.isResumedState()) {
            drawer.finish();
            return;
        }
        Intent intent = new Intent(context, AppDrawerActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        ActivityOptions options = ActivityOptions.makeBasic();
        options.setLaunchDisplayId(displayId);
        showTaskbar(context, displayId);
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
        hideTaskbar(context, displayId);
        context.startActivity(intent, options.toBundle());
    }

    private static void showTaskbar(Context context, int displayId) {
        TaskbarService.showTaskbar();
        Intent service = new Intent(context, TaskbarService.class);
        service.setAction(TaskbarService.ACTION_SHOW);
        service.putExtra(TaskbarService.EXTRA_DISPLAY_ID, displayId);
        context.startForegroundService(service);
    }

    private static void hideTaskbar(Context context, int displayId) {
        TaskbarService.hideTaskbar();
        Intent service = new Intent(context, TaskbarService.class);
        service.setAction(TaskbarService.ACTION_HIDE);
        service.putExtra(TaskbarService.EXTRA_DISPLAY_ID, displayId);
        context.startForegroundService(service);
    }

    private static void notifyNeedsAccessibility(Context context, String action) {
        Toast.makeText(context,
                action + ": enable Moto Desktop accessibility service for system navigation",
                Toast.LENGTH_SHORT).show();
    }
}
