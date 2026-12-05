package www.alzahlof.com;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.IBinder;

public final class AdhanPlaybackService extends Service {
    private MediaPlayer player;
    private static final String CHANNEL = "adhan_playback";
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(72, notification());
        stopPlayer();
        String voice = intent == null ? "makkah" : intent.getStringExtra("voice");
        float volume = Math.max(0, Math.min(100, intent == null ? 50 : intent.getIntExtra("volume", 50))) / 100f;
        String asset = "audio/adhan-makkah.mp3";
        if ("madinah".equals(voice)) asset = "audio/adhan-madinah.mp3";
        else if ("aqsa".equals(voice)) asset = "audio/adhan-al-aqsa.mp3";
        try {
            AssetFileDescriptor fd = getAssets().openFd(asset);
            player = new MediaPlayer();
            if (Build.VERSION.SDK_INT >= 21) player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength()); fd.close();
            player.setVolume(volume, volume);
            player.setOnCompletionListener(p -> stopSelf(startId));
            player.setOnErrorListener((p, what, extra) -> { stopSelf(startId); return true; });
            player.prepare(); player.start();
        } catch (Exception e) { stopSelf(startId); }
        return START_NOT_STICKY;
    }
    private Notification notification() {
        NotificationManager manager = (NotificationManager)getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Adhan playback", NotificationManager.IMPORTANCE_LOW));
            return new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("Prayer time").setContentText("Playing Adhan").build();
        }
        return new Notification.Builder(this).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Prayer time").setContentText("Playing Adhan").build();
    }
    private void stopPlayer() { if (player != null) { try { if (player.isPlaying()) player.stop(); } catch (Exception ignored) { } player.release(); player = null; } }
    @Override public void onDestroy() { stopPlayer(); stopForeground(true); super.onDestroy(); }
    @Override public IBinder onBind(Intent intent) { return null; }
}
