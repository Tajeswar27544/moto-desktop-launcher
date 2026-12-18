package io.github.tajeswar27544.motodesktop;

import android.app.Activity;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.widget.GridView;
import android.widget.Toast;

import java.util.List;

/** Full-screen app drawer, opened from the taskbar on the desktop display. */
public class AppDrawerActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        List<ResolveInfo> apps = Apps.load(this);

        GridView grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(96));
        grid.setHorizontalSpacing(dp(8));
        grid.setVerticalSpacing(dp(8));
        grid.setPadding(dp(8), dp(8), dp(8), dp(80));
        grid.setClipToPadding(false);
        grid.setBackgroundColor(Color.rgb(20, 20, 24));
        grid.setAdapter(new Apps.Adapter(this, apps));
        grid.setOnItemClickListener((parent, view, position, id) -> {
            String pkg = apps.get(position).activityInfo.packageName;
            Recents.note(this, pkg);
            Apps.launch(this, pkg);
            finish();
        });
        grid.setOnItemLongClickListener((parent, view, position, id) -> {
            String pkg = apps.get(position).activityInfo.packageName;
            Recents.togglePin(this, pkg);
            Toast.makeText(this,
                    (Recents.isPinned(this, pkg) ? "Pinned " : "Unpinned ")
                            + Apps.label(this, pkg),
                    Toast.LENGTH_SHORT).show();
            return true;
        });
        setContentView(grid);
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics()));
    }
}
