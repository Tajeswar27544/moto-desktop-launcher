package io.github.tajeswar27544.motodesktop;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

/**
 * Desktop-mode home. Starts the overlay taskbar service for this display, or
 * falls back to an in-window taskbar when the overlay permission is missing.
 */
public class HomeActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int displayId = getWindowManager().getDefaultDisplay().getDisplayId();

        if (Settings.canDrawOverlays(this)) {
            Intent service = new Intent(this, TaskbarService.class);
            service.putExtra(TaskbarService.EXTRA_DISPLAY_ID, displayId);
            startForegroundService(service);
            setContentView(placeholder());
        } else {
            Toast.makeText(this, R.string.overlay_hint, Toast.LENGTH_LONG).show();
            setContentView(fallbackUi());
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        TaskbarService.showTaskbar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        TaskbarService.showTaskbar();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        TaskbarService.showTaskbar();
    }

    @Override
    public void onTopResumedActivityChanged(boolean isTopResumedActivity) {
        super.onTopResumedActivityChanged(isTopResumedActivity);
        if (isTopResumedActivity) {
            TaskbarService.showTaskbar();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            TaskbarService.showTaskbar();
        }
    }

    private View placeholder() {
        View view = new View(this);
        view.setBackgroundColor(Color.TRANSPARENT);
        return view;
    }

    private View fallbackUi() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);

        layout.addView(new View(this), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        View bar = TaskbarBar.build(this, new TaskbarBar.Listener() {
            @Override
            public void onApps() {
                startActivity(new Intent(HomeActivity.this, AppDrawerActivity.class));
            }

            @Override
            public void onLaunch(String pkg) {
                Recents.note(HomeActivity.this, pkg);
                Apps.launch(HomeActivity.this, pkg);
            }
        });
        layout.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        return layout;
    }
}
