package www.alzahlof.com;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import org.json.JSONObject;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AdhanScheduler {
    private static final String[] PRAYERS = {"Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"};
    private static final int[] IDS = {4101, 4102, 4103, 4104, 4105};
    private AdhanScheduler() { }

    static void schedule(Context context) {
        try {
            android.content.SharedPreferences prefs = context.getSharedPreferences("prayer_display", Context.MODE_PRIVATE);
            JSONObject times = new JSONObject(prefs.getString("prayer_cache", "{}"));
            JSONObject settings = new JSONObject(prefs.getString("adhan_settings", "{}"));
            JSONObject perPrayer = settings.optJSONObject("adhan");
            boolean enabled = settings.optBoolean("enabled", true);
            AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (manager == null) return;
            long now = System.currentTimeMillis();
            for (int i = 0; i < PRAYERS.length; i++) {
                String prayer = PRAYERS[i];
                PendingIntent pending = pending(context, prayer, IDS[i]);
                boolean active = enabled && (perPrayer == null || perPrayer.optBoolean(prayer, true));
                long at = active ? nextTime(times.optString(prayer, ""), now) : -1;
                if (at < 0) { manager.cancel(pending); continue; }
                if (Build.VERSION.SDK_INT >= 23) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending);
                else manager.setExact(AlarmManager.RTC_WAKEUP, at, pending);
            }
        } catch (Exception ignored) { }
    }

    private static PendingIntent pending(Context context, String prayer, int id) {
        Intent intent = new Intent(context, AdhanAlarmReceiver.class)
                .setAction("www.alzahlof.com.ADHAN." + prayer).putExtra("prayer", prayer);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(context, id, intent, flags);
    }

    private static long nextTime(String value, long now) {
        Matcher m = Pattern.compile("(?i)(\\d{1,2}):(\\d{2})\\s*(AM|PM)").matcher(value);
        if (!m.find()) return -1;
        int hour = Integer.parseInt(m.group(1)) % 12;
        if ("PM".equalsIgnoreCase(m.group(3))) hour += 12;
        int minute = Integer.parseInt(m.group(2));
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Pacific/Auckland"), Locale.US);
        c.setTimeInMillis(now); c.set(Calendar.HOUR_OF_DAY, hour); c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_YEAR, 1);
        return c.getTimeInMillis();
    }
}
