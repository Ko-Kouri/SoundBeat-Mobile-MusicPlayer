package com.soundbeat.player;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;

/**
 * Invisible trampoline for widget buttons. A tap on a widget is allowed to start an activity even when
 * the app process is dead, so this works where a plain broadcast does not: it hands the action to the
 * running player, or boots the app and lets it run the action once the queue is back.
 * (Translucent instead of NoDisplay: some launchers / Android versions drop NoDisplay trampolines.)
 */
public class WidgetActionActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            String a = getIntent() == null ? null : getIntent().getStringExtra("a");
            if (a == null && getIntent() != null && getIntent().getAction() != null)
                a = getIntent().getAction().replace("sb.widget.", ""); // fallback if the extra got lost
            Log.i("SBWidget", "widget button: " + a);
            MediaControlPlugin.dispatch(getApplicationContext(), a);
        } catch (Throwable e) {
            Log.w("SBWidget", "widget action failed", e);
        } finally {
            finish();
            overridePendingTransition(0, 0);
        }
    }
}
