package com.soundbeat.player;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Manifest-declared, so notification buttons always reach the app (no runtime registration needed). */
public class MediaActionReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        MediaControlPlugin.dispatch(c, i.getStringExtra("a"));
    }
}
