package com.dbg.ids2;

import android.app.Activity;
import android.content.ContentResolver;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        StringBuilder sb = new StringBuilder();
        sb.append("MODEL: ").append(Build.MODEL).append("\n");
        sb.append("BRAND: ").append(Build.BRAND).append("\n");
        sb.append("DEVICE: ").append(Build.DEVICE).append("\n");
        sb.append("BOARD: ").append(Build.BOARD).append("\n");
        sb.append("MANUFACTURER: ").append(Build.MANUFACTURER).append("\n");
        sb.append("PRODUCT: ").append(Build.PRODUCT).append("\n");
        sb.append("FINGERPRINT: ").append(Build.FINGERPRINT).append("\n");
        sb.append("DISPLAY: ").append(Build.DISPLAY).append("\n");
        String serial = "?";
        try { serial = Build.getSerial(); } catch (Throwable t) { serial = "err:" + t; }
        sb.append("getSerial(): ").append(serial).append("\n");
        sb.append("ro.serialno: ").append(getProp("ro.serialno")).append("\n");
        sb.append("ro.product.model(prop): ").append(getProp("ro.product.model")).append("\n");
        String aid = "?";
        try {
            ContentResolver cr = getContentResolver();
            aid = Settings.Secure.getString(cr, "android_id");
        } catch (Throwable t) { aid = "err:" + t; }
        sb.append("ANDROID_ID: ").append(aid).append("\n");
        String mac = "?";
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            WifiInfo wi = wm.getConnectionInfo();
            mac = wi.getMacAddress();
        } catch (Throwable t) { mac = "err:" + t; }
        sb.append("WIFI_MAC: ").append(mac).append("\n");

        TextView tv = new TextView(this);
        tv.setText(sb.toString());
        tv.setTextSize(15);
        tv.setPadding(40, 60, 40, 40);
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        setContentView(sv);
    }

    private String getProp(String k) {
        try {
            Class<?> c = Class.forName("android.os.SystemProperties");
            Object v = c.getMethod("get", String.class).invoke(null, k);
            return v == null ? "null" : v.toString();
        } catch (Throwable t) { return "err"; }
    }
}