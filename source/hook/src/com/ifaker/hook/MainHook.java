package com.ifaker.hook;

import android.content.ContentResolver;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class MainHook implements IXposedHookLoadPackage {

    private static final String[] RULE_PATHS = {
        "/system/etc/ifaker_rules.conf",
        "/data/local/tmp/ifaker_rules.conf"
    };

    private static String[] matchRule(String pkg) {
        for (String path : RULE_PATHS) {
            try {
                File f = new File(path);
                if (!f.exists() || !f.canRead()) continue;
                BufferedReader br = new BufferedReader(new FileReader(f));
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.length() == 0 || line.startsWith("#")) continue;
                    String[] parts = line.split("\\|");
                    if (parts.length >= 12 && parts[0].trim().equals(pkg)) {
                        br.close();
                        return parts;
                    }
                }
                br.close();
            } catch (Throwable t) { }
        }
        return null;
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) throws Throwable {
        String pkg = lp.packageName;
        if (pkg == null) return;
        if (pkg.equals("com.ifaker.hook") || pkg.equals("com.ifaker.panel")) return;
        if (pkg.equals("android")) return;

        String[] r = matchRule(pkg);
        if (r == null) return;

        final String model = r[1];
        final String brand = r[2];
        final String device = r[3];
        final String board = r[4];
        final String manuf = r[5];
        final String product = r[6];
        final String finger = r[7];
        final String display = r[8];
        final String serial = r[9];
        final String aid = r[10];
        final String mac = r[11];

        try {
            XposedHelpers.setStaticObjectField(Build.class, "MODEL", model);
            XposedHelpers.setStaticObjectField(Build.class, "BRAND", brand);
            XposedHelpers.setStaticObjectField(Build.class, "DEVICE", device);
            XposedHelpers.setStaticObjectField(Build.class, "BOARD", board);
            XposedHelpers.setStaticObjectField(Build.class, "MANUFACTURER", manuf);
            XposedHelpers.setStaticObjectField(Build.class, "PRODUCT", product);
            XposedHelpers.setStaticObjectField(Build.class, "FINGERPRINT", finger);
            XposedHelpers.setStaticObjectField(Build.class, "DISPLAY", display);
        } catch (Throwable t) {
            XposedBridge.log("ifaker build fields: " + t);
        }

        if (serial != null && serial.length() > 0) {
            try {
                XposedHelpers.findAndHookMethod("android.os.Build", null, "getSerial", new XC_MethodReplacement() {
                    protected Object replaceHookedMethod(MethodHookParam param) { return serial; }
                });
            } catch (Throwable t) { XposedBridge.log("ifaker serial " + t); }
        }

        try {
            XposedHelpers.findAndHookMethod("android.os.SystemProperties", null, "get",
                String.class, String.class, new XC_MethodHook() {
                    protected void beforeHookedMethod(MethodHookParam param) {
                        String v = mapProp((String) param.args[0], model, brand, device, manuf, product, finger, serial);
                        if (v != null) param.setResult(v);
                    }
                });
        } catch (Throwable t) { XposedBridge.log("ifaker sp2 " + t); }

        try {
            XposedHelpers.findAndHookMethod("android.os.SystemProperties", null, "get",
                String.class, new XC_MethodHook() {
                    protected void beforeHookedMethod(MethodHookParam param) {
                        String v = mapProp((String) param.args[0], model, brand, device, manuf, product, finger, serial);
                        if (v != null) param.setResult(v);
                    }
                });
        } catch (Throwable t) { XposedBridge.log("ifaker sp1 " + t); }

        if (aid != null && aid.length() > 0) {
            try {
                XposedHelpers.findAndHookMethod("android.provider.Settings$Secure", null, "getString",
                    ContentResolver.class, String.class, new XC_MethodHook() {
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if ("android_id".equals(param.args[1])) param.setResult(aid);
                        }
                    });
            } catch (Throwable t) { XposedBridge.log("ifaker aid " + t); }
        }

        if (mac != null && mac.length() > 0) {
            try {
                XposedHelpers.findAndHookMethod("android.net.wifi.WifiInfo", null, "getMacAddress", new XC_MethodReplacement() {
                    protected Object replaceHookedMethod(MethodHookParam param) { return mac; }
                });
            } catch (Throwable t) { XposedBridge.log("ifaker mac " + t); }
        }

        XposedBridge.log("ifaker: hook applied -> " + pkg + " as " + model);
    }

    private static String mapProp(String k, String model, String brand, String device,
                                  String manuf, String product, String finger, String serial) {
        if (k == null) return null;
        if (k.equals("ro.product.model") || k.equals("ro.product.vendor.model") || k.equals("ro.product.odm.model")) return model;
        if (k.equals("ro.product.brand") || k.equals("ro.product.vendor.brand")) return brand;
        if (k.equals("ro.product.device") || k.equals("ro.product.vendor.device")) return device;
        if (k.equals("ro.product.manufacturer") || k.equals("ro.product.vendor.manufacturer")) return manuf;
        if (k.equals("ro.product.name")) return product;
        if (k.equals("ro.build.fingerprint")) return finger;
        if (k.equals("ro.serialno") || k.equals("ro.boot.serialno")) return serial;
        return null;
    }
}