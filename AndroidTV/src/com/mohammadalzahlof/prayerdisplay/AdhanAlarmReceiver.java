package www.alzahlof.com;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import org.json.JSONObject;

public final class AdhanAlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String prayer = intent == null ? null : intent.getStringExtra("prayer");
        if (prayer == null) { AdhanScheduler.schedule(context); return; }
        try {
            android.content.SharedPreferences prefs = context.getSharedPreferences("prayer_display", Context.MODE_PRIVATE);
            JSONObject settings = new JSONObject(prefs.getString("adhan_settings", "{}"));
            JSONObject perPrayer = settings.optJSONObject("adhan");
            if (settings.optBoolean("enabled", true) && (perPrayer == null || perPrayer.optBoolean(prayer, true))) {
                Intent play = new Intent(context, AdhanPlaybackService.class)
                        .putExtra("voice", settings.optString("adhanVoice", "makkah"))
                        .putExtra("volume", Math.max(0, Math.min(100, settings.optInt("adhanVolume", 50))));
                if (android.os.Build.VERSION.SDK_INT >= 26) context.startForegroundService(play);
                else context.startService(play);
            }
        } catch (Exception ignored) { }
        AdhanScheduler.schedule(context);
    }
}
