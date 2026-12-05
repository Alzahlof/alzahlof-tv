package www.alzahlof.com;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class ReleaseUpdateBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        ReleaseUpdateReceiver.schedule(context);
        ReleaseUpdateReceiver.checkNow(context);
    }
}
