package com.soundbeat.player;

import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(MusicLibraryPlugin.class);
        registerPlugin(MediaControlPlugin.class);
        registerPlugin(FileOpsPlugin.class);
        registerPlugin(ImmersivePlugin.class);
        super.onCreate(savedInstanceState);
        if (getIntent() != null && getIntent().getBooleanExtra("sb_bg", false)) MediaControlPlugin.bgLaunch = true;
        // a widget button may need to start playback while the screen is off / app is hidden
        try { getBridge().getWebView().getSettings().setMediaPlaybackRequiresUserGesture(false); } catch (Exception ignored) {}
        Window w = getWindow();
        // True full screen: the web view draws under the status bar, the navigation bar and the camera cut-out.
        WindowCompat.setDecorFitsSystemWindows(w, false);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.getDecorView().setBackgroundColor(Color.BLACK);
        if (Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        // keep the keyboard from covering inputs now that the window no longer resizes by itself
        View content = findViewById(android.R.id.content);
        ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
            // pad only while the keyboard is really visible; a stale value used to leave a dead strip
            // at the bottom and bring the system bars back (= "exits full screen") after a tab tap
            boolean vis = insets.isVisible(WindowInsetsCompat.Type.ime());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            int pad = vis ? ime.bottom : 0;
            if (v.getPaddingBottom() != pad) {
                v.setPadding(0, 0, 0, pad);
                View wv = getBridge() != null ? getBridge().getWebView() : null;
                if (wv != null) wv.post(wv::requestLayout);
            }
            if (!vis) v.post(this::hideBars);
            return insets;
        });
        hideBars();
    }

    @Override
    public void onResume() {
        super.onResume();
        hideBars();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideBars();
    }

    private boolean immersive = true; // status + navigation bar hidden everywhere

    /** Called from ImmersivePlugin: true = hide status bar AND navigation bar (player / car mode). */
    public void setImmersive(boolean on) {
        immersive = on;
        runOnUiThread(this::hideBars);
    }

    /** Status bar is always hidden; the navigation bar too while the player is open (swipe from the edge shows it briefly). */
    private void hideBars() {
        WindowInsetsControllerCompat c = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        c.hide(WindowInsetsCompat.Type.statusBars());
        if (immersive) c.hide(WindowInsetsCompat.Type.navigationBars());
        else c.show(WindowInsetsCompat.Type.navigationBars());
    }
}
