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
        if (Settings.canDrawOverlays(this)) {
            ensureTaskbar();
            setContentView(placeholder());
        } else {
            Toast.makeText(this, R.string.overlay_hint, Toast.LENGTH_LONG).show();
            setContentView(fallbackUi());
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        ensureTaskbar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ensureTaskbar();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        ensureTaskbar();
    }

    @Override
    public void onTopResumedActivityChanged(boolean isTopResumedActivity) {
        super.onTopResumedActivityChanged(isTopResumedActivity);
        if (isTopResumedActivity) {
            ensureTaskbar();
        }
    }

    private void ensureTaskbar() {
        if (Settings.canDrawOverlays(this)) {
            TaskbarService.showTaskbar();
            Intent service = new Intent(this, TaskbarService.class);
            service.setAction(TaskbarService.ACTION_SHOW);
            service.putExtra(TaskbarService.EXTRA_DISPLAY_ID,
                    getWindowManager().getDefaultDisplay().getDisplayId());
            startForegroundService(service);
        }
    }

    private View placeholder() {
        View view = new View(this);
        view.setBackgroundColor(Color.TRANSPARENT);
        return view;
    }

    private View fallbackUi() {
        FrameLayout layout = new FrameLayout(this);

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

            @Override
            public void onBack() {
            }

            @Override
            public void onHome() {
            }

            @Override
            public void onRecents() {
            }
        });
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        layout.addView(bar, params);

        return layout;
    }
}
