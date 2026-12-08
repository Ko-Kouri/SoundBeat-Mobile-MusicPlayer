package com.soundbeat.player;

import android.app.Activity;
import android.content.ContentUris;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;

import com.getcapacitor.JSArray;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.util.ArrayList;
import java.util.List;

/** Deletes songs through the system confirmation dialog (Android 11+). */
@CapacitorPlugin(name = "FileOps")
public class FileOpsPlugin extends Plugin {
    private ActivityResultLauncher<IntentSenderRequest> launcher;
    private PluginCall pending;

    @Override
    public void load() {
        launcher = getActivity().registerForActivityResult(new ActivityResultContracts.StartIntentSenderForResult(), r -> {
            PluginCall c = pending;
            pending = null;
            if (c == null) return;
            if (r.getResultCode() == Activity.RESULT_OK) c.resolve(); else c.reject("cancelled");
        });
    }

    @PluginMethod
    public void deleteSongs(PluginCall call) {
        try {
            JSArray a = call.getArray("ids");
            List<Uri> us = new ArrayList<>();
            for (int i = 0; i < a.length(); i++)
                us.add(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, a.getLong(i)));
            if (Build.VERSION.SDK_INT < 30) {
                for (Uri u : us) getContext().getContentResolver().delete(u, null, null);
                call.resolve();
                return;
            }
            pending = call;
            launcher.launch(new IntentSenderRequest.Builder(
                MediaStore.createDeleteRequest(getContext().getContentResolver(), us).getIntentSender()).build());
        } catch (Exception e) {
            pending = null;
            call.reject("delete failed: " + e.getMessage());
        }
    }
}
