package com.soundbeat.player;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import com.getcapacitor.JSObject;

import java.io.FileInputStream;

/**
 * Foreground service that keeps playback alive and owns the media notification.
 *
 * Normal case: the web view plays the audio and this service only shows the notification.
 *
 * When the user swipes the app away from "Recents" the web view (and so its audio) is destroyed.
 * Before that happens the web view keeps this service informed (queue, position, repeat...). If music
 * is playing at that moment the service takes over with a native MediaPlayer and carries on with the
 * same queue. When the app is opened again the web view asks for the state back (MediaControlPlugin.nativeState)
 * and continues from the exact position.
 */
public class PlaybackService extends Service {
    static Notification notif;
    static final int ID = 7;
    static final String CH = "sb_playback", A_TAKEOVER = "takeover";

    /** What the web view last told us. Written from the plugin thread, read on the main thread. */
    static final class Snap {
        volatile String[] p = new String[0], t = new String[0], a = new String[0];
        volatile int i, off, rep;
        volatile double pos, spd = 1;
        volatile boolean playing, sleepEnd;
        volatile long at, sleepAt;
    }
    static final Snap snap = new Snap();
    static volatile boolean hasSnap;
    /** Cover of the song the web view is playing (used for the first song after a take-over). */
    static volatile Bitmap art;
    /** True while the native player (not the web view) owns playback. */
    static volatile boolean nativeOn;
    static volatile PlaybackService inst;

    // ---------------- called by MediaControlPlugin (plugin thread) ----------------

    static void setQueue(String[] p, String[] t, String[] a, int i, int off, int rep, double spd,
                         long sleepAt, boolean sleepEnd, double pos, boolean playing) {
        if (nativeOn) return;
        snap.p = p; snap.t = t; snap.a = a;
        snap.i = i; snap.off = off; snap.rep = rep; snap.spd = spd;
        snap.sleepAt = sleepAt; snap.sleepEnd = sleepEnd;
        snap.pos = pos; snap.playing = playing; snap.at = SystemClock.elapsedRealtime();
        hasSnap = p != null && p.length > 0;
    }

    static void setTick(double pos, boolean playing, int absIndex) {
        if (nativeOn) return;
        snap.pos = pos; snap.playing = playing; snap.at = SystemClock.elapsedRealtime();
        int rel = absIndex - snap.off;
        if (rel >= 0 && rel < snap.p.length) snap.i = rel;
    }

    /** The UI is going away while music may be playing. Returns true when the service carries on playing. */
    static boolean takeOver(final Context c) {
        if (nativeOn) return true;
        if (!hasSnap || !snap.playing) return false;
        final PlaybackService s = inst;
        if (s != null) {
            s.h.post(new Runnable() { @Override public void run() { s.startNative(); } });
            return true;
        }
        try {
            Intent i = new Intent(c, PlaybackService.class).setAction(A_TAKEOVER);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
            return true;
        } catch (Exception e) { return false; }
    }

    /** State for the web view after it was reopened; release = stop the native player (the web view takes over). */
    static JSObject state(boolean release) {
        JSObject o = new JSObject();
        final PlaybackService s = inst;
        if (!nativeOn || s == null) { o.put("active", false); return o; }
        if (s.P == null || s.mp == null) { // nothing playable: just let the web view take over
            if (release) s.h.post(new Runnable() { @Override public void run() { s.handBack(); } });
            o.put("active", false);
            return o;
        }
        int i = s.idx;
        double pos = 0;
        try { pos = s.mp.getCurrentPosition() / 1000.0; } catch (Exception ignored) {}
        o.put("active", true);
        o.put("path", i >= 0 && i < s.P.length ? s.P[i] : "");
        o.put("pos", pos);
        o.put("playing", s.playing);
        if (release) s.h.post(new Runnable() { @Override public void run() { s.handBack(); } });
        return o;
    }

    // ---------------- service ----------------

    final Handler h = new Handler(Looper.getMainLooper());
    private String[] P, T, A;
    private int idx, rep, fails;
    private float spd = 1f;
    private boolean playing, sleepEnd, resumeOnGain, noisyReg;
    private MediaPlayer mp;
    private MediaSession ms;
    private Bitmap curArt, jsArt;
    private AudioFocusRequest focusReq;

    private final Runnable idleKill = new Runnable() { @Override public void run() { shutdown(); } };
    private final Runnable sleepStop = new Runnable() { @Override public void run() { if (nativeOn) pauseNow(false); } };

    private final AudioManager.OnAudioFocusChangeListener focusL = new AudioManager.OnAudioFocusChangeListener() {
        @Override public void onAudioFocusChange(int c) {
            if (!nativeOn || mp == null) return;
            try {
                if (c == AudioManager.AUDIOFOCUS_LOSS) { resumeOnGain = false; pauseNow(false); }
                else if (c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) { if (playing) { resumeOnGain = true; pauseNow(true); } }
                else if (c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) mp.setVolume(.25f, .25f);
                else if (c == AudioManager.AUDIOFOCUS_GAIN) { mp.setVolume(1f, 1f); if (resumeOnGain) { resumeOnGain = false; playNow(); } }
            } catch (Exception ignored) {}
        }
    };

    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { if (nativeOn) pauseNow(false); }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() { super.onCreate(); inst = this; }

    @Override public void onDestroy() {
        if (nativeOn) stopNative();
        if (inst == this) inst = null;
        super.onDestroy();
    }

    @Override public int onStartCommand(Intent i, int f, int s) {
        if (i != null && A_TAKEOVER.equals(i.getAction())) {
            startNative();
            return START_NOT_STICKY;
        }
        h.removeCallbacks(idleKill);
        if (nativeOn) return START_NOT_STICKY; // native player owns the notification
        if (notif == null) { stopSelf(); return START_NOT_STICKY; }
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(ID, notif);
        return START_NOT_STICKY;
    }

    /** User swiped the app away. Safety net: normally MediaControlPlugin.handleOnDestroy already did the take-over. */
    @Override public void onTaskRemoved(Intent rootIntent) {
        if (!nativeOn && hasSnap && snap.playing) startNative();
        super.onTaskRemoved(rootIntent);
    }

    // ---------------- native engine ----------------

    private void startNative() {
        if (nativeOn) return;
        Snap s = snap;
        String[] p = s.p;
        if (p == null || p.length == 0) { startForegroundFallback(); stopSelf(); return; }
        P = p; T = s.t; A = s.a; rep = s.rep;
        spd = s.spd > 0 ? (float) s.spd : 1f;
        sleepEnd = s.sleepEnd;
        int i = Math.max(0, Math.min(p.length - 1, s.i));
        long pos = (long) (s.pos * 1000) + (s.playing ? SystemClock.elapsedRealtime() - s.at : 0);
        jsArt = art;
        nativeOn = true;
        h.removeCallbacks(idleKill);
        boolean play = true;
        if (s.sleepAt > 0) {
            long d = s.sleepAt - System.currentTimeMillis();
            if (d <= 0) play = false; else h.postDelayed(sleepStop, d);
        }
        if (ms == null) {
            ms = new MediaSession(this, "SoundBeatNative");
            ms.setCallback(new MediaSession.Callback() {
                @Override public void onPlay() { command("play"); }
                @Override public void onPause() { command("pause"); }
                @Override public void onSkipToNext() { command("next"); }
                @Override public void onSkipToPrevious() { command("prev"); }
                @Override public void onSeekTo(long posMs) { try { if (mp != null) { mp.seekTo((int) posMs); refresh(); } } catch (Exception ignored) {} }
            });
            ms.setActive(true);
        }
        if (!noisyReg) {
            try { registerReceiver(noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)); noisyReg = true; } catch (Exception ignored) {}
        }
        playIndex(i, pos, play);
    }

    private void playIndex(int i, long pos, boolean play) {
        releasePlayer();
        idx = i;
        MediaPlayer m = new MediaPlayer();
        try {
            m.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            m.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
            try { m.setDataSource(P[i]); }
            catch (Exception e) { FileInputStream fi = new FileInputStream(P[i]); try { m.setDataSource(fi.getFD()); } finally { fi.close(); } }
            m.prepare();
        } catch (Exception e) {
            try { m.release(); } catch (Exception ignored) {}
            if (++fails < P.length && i < P.length - 1) playIndex(i + 1, 0, play);
            else { fails = 0; playing = false; refresh(); armIdle(); }
            return;
        }
        fails = 0;
        mp = m;
        m.setOnCompletionListener(new MediaPlayer.OnCompletionListener() { @Override public void onCompletion(MediaPlayer x) { onDone(); } });
        m.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override public boolean onError(MediaPlayer x, int w, int e) {
                if (idx < P.length - 1) playIndex(idx + 1, 0, true); else { playing = false; refresh(); }
                return true;
            }
        });
        try { if (pos > 1000 && pos < m.getDuration() - 500) m.seekTo((int) pos); } catch (Exception ignored) {}
        if (jsArt != null) { curArt = jsArt; jsArt = null; } else curArt = embeddedArt(P[i]);
        if (play) playNow(); else { playing = false; refresh(); armIdle(); }
    }

    private void onDone() {
        if (!nativeOn || mp == null) return;
        try {
            if (sleepEnd) { sleepEnd = false; playing = false; refresh(); armIdle(); return; }
            if (rep == 2) { mp.seekTo(0); mp.start(); return; }
            if (idx < P.length - 1) playIndex(idx + 1, 0, true);
            else if (rep == 1) playIndex(0, 0, true);
            else { playing = false; mp.seekTo(0); refresh(); armIdle(); }
        } catch (Exception ignored) {}
    }

    private void playNow() {
        if (mp == null) return;
        try {
            if (!requestFocus()) return;
            mp.setVolume(1f, 1f);
            mp.start();
            if (spd != 1f && Build.VERSION.SDK_INT >= 23) {
                try { mp.setPlaybackParams(new PlaybackParams().setSpeed(spd)); } catch (Exception ignored) {}
            }
            playing = true;
            h.removeCallbacks(idleKill);
        } catch (Exception ignored) {}
        refresh();
    }

    private void pauseNow(boolean keepFocus) {
        try { if (mp != null && mp.isPlaying()) mp.pause(); } catch (Exception ignored) {}
        playing = false;
        if (!keepFocus) abandonFocus();
        refresh();
        armIdle();
    }

    /** Notification / lock screen / headset button, routed here by MediaControlPlugin.dispatch while the native player runs. */
    void command(String a) {
        if (!nativeOn || a == null) return;
        try {
            if ("play".equals(a)) { resumeOnGain = false; playNow(); }
            else if ("pause".equals(a)) pauseNow(false);
            else if ("next".equals(a)) playIndex(idx < P.length - 1 ? idx + 1 : 0, 0, true);
            else if ("prev".equals(a)) {
                int pos = mp != null ? mp.getCurrentPosition() : 0;
                if (pos > 3000 && mp != null) { mp.seekTo(0); refresh(); }
                else playIndex(idx > 0 ? idx - 1 : P.length - 1, 0, true);
            }
            else if ("stop".equals(a)) shutdown();
        } catch (Exception ignored) {}
    }

    private boolean requestFocus() {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return true;
        int r;
        if (Build.VERSION.SDK_INT >= 26) {
            if (focusReq == null) focusReq = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setOnAudioFocusChangeListener(focusL).build();
            r = am.requestAudioFocus(focusReq);
        } else {
            r = am.requestAudioFocus(focusL, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        }
        return r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }

    private void abandonFocus() {
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            if (Build.VERSION.SDK_INT >= 26) { if (focusReq != null) am.abandonAudioFocusRequest(focusReq); }
            else am.abandonAudioFocus(focusL);
        } catch (Exception ignored) {}
    }

    private Bitmap embeddedArt(String path) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(path);
            byte[] b = r.getEmbeddedPicture();
            if (b == null) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(b, 0, b.length, o);
            int k = 1;
            while (o.outWidth / (k * 2) >= 512 && o.outHeight / (k * 2) >= 512) k *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = k;
            return BitmapFactory.decodeByteArray(b, 0, b.length, o);
        } catch (Exception e) { return null; }
        finally { try { r.release(); } catch (Exception ignored) {} }
    }

    private void armIdle() { h.removeCallbacks(idleKill); h.postDelayed(idleKill, 5 * 60 * 1000L); }

    private PendingIntent act(String a, int code) {
        Intent i = new Intent(this, MediaActionReceiver.class).setAction(MediaControlPlugin.ACT).putExtra("a", a);
        return PendingIntent.getBroadcast(this, 20 + code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification build(String title, String artist) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel(CH) == null) {
            NotificationChannel ch = new NotificationChannel(CH, "Playback", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        nb.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title).setContentText(artist)
            .setLargeIcon(curArt).setOnlyAlertOnce(true).setShowWhen(false).setOngoing(playing)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous, "Previous", act("prev", 1)).build())
            .addAction(new Notification.Action.Builder(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                playing ? "Pause" : "Play", act(playing ? "pause" : "play", 2)).build())
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next, "Next", act("next", 3)).build())
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Close", act("stop", 4)).build())
            .setStyle(new Notification.MediaStyle().setMediaSession(ms.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        if (open != null) nb.setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE));
        return nb.build();
    }

    /** Pushes title / position / buttons to the session and the notification. */
    private void refresh() {
        if (!nativeOn || ms == null || P == null) return;
        String title = idx < T.length ? T[idx] : "", artist = idx < A.length ? A[idx] : "";
        int dur = 0, pos = 0;
        try { if (mp != null) { dur = mp.getDuration(); pos = mp.getCurrentPosition(); } } catch (Exception ignored) {}
        try {
            MediaMetadata.Builder mb = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, dur);
            if (curArt != null) mb.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, curArt);
            ms.setMetadata(mb.build());
            ms.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                    | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, pos, playing ? spd : 0f).build());
            Notification n = build(title, artist);
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(ID, n);
        } catch (Exception ignored) {}
    }

    private void startForegroundFallback() {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && nm.getNotificationChannel(CH) == null)
                    nm.createNotificationChannel(new NotificationChannel(CH, "Playback", NotificationManager.IMPORTANCE_LOW));
            }
            Notification n = (Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this))
                .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Sound Beat").build();
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(ID, n);
        } catch (Exception ignored) {}
    }

    private void releasePlayer() {
        if (mp == null) return;
        try { mp.setOnCompletionListener(null); mp.setOnErrorListener(null); mp.stop(); } catch (Exception ignored) {}
        try { mp.release(); } catch (Exception ignored) {}
        mp = null;
    }

    /** Releases everything the native player holds (the service itself keeps running). */
    private void stopNative() {
        h.removeCallbacks(idleKill);
        h.removeCallbacks(sleepStop);
        releasePlayer();
        abandonFocus();
        if (noisyReg) { try { unregisterReceiver(noisy); } catch (Exception ignored) {} noisyReg = false; }
        if (ms != null) { try { ms.setActive(false); ms.release(); } catch (Exception ignored) {} ms = null; }
        playing = false;
        nativeOn = false;
    }

    /** The web view is back and plays by itself again: drop the native player; the web view will post its own notification. */
    private void handBack() {
        if (!nativeOn) return;
        stopNative();
        // if the web view never posts a notification (e.g. it only restored a paused song), don't linger
        h.postDelayed(idleKill, 6000);
    }

    private void shutdown() {
        if (nativeOn) stopNative();
        try { stopForeground(true); } catch (Exception ignored) {}
        stopSelf();
    }
}
