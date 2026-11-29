package com.ifaker.panel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class MainActivity extends Activity {

    private static final String RULES = "/data/adb/modules/identity_faker/system/etc/ifaker_rules.conf";
    private static final String LIVE  = "/system/etc/ifaker_rules.conf";
    private static final String LSPDB = "/data/adb/lspd/config/modules_config.db";
    private static final String HOOKPKG = "com.ifaker.hook";

    private static final String[][] TPL = {
        {"CLT-L29","HUAWEI","HWCLT","CLT","HUAWEI","HUAWEI/CLT-L29/HWCLT:9/HUAWEICLT-L29/203C432R1:user/release-keys","CLT-L29 9.1.0.300(C432E232R1P1)","华为 P20 Pro"},
        {"LYA-L29","HUAWEI","HWLYA","LYA","HUAWEI","HUAWEI/LYA-L29/HWLYA:9/HUAWEILYA-L29/203C432R1:user/release-keys","LYA-L29 9.1.0.300(C432E232R1P1)","华为 Mate 20 Pro"},
        {"ELE-L29","HUAWEI","HWELE","ELE","HUAWEI","HUAWEI/ELE-L29/HWELE:9/HUAWEIELE-L29/203C432R1:user/release-keys","ELE-L29 9.1.0.300(C432E232R1P1)","华为 P30"},
        {"VOG-L29","HUAWEI","HWVOG","VOG","HUAWEI","HUAWEI/VOG-L29/HWVOG:9/HUAWEIVOG-L29/203C432R1:user/release-keys","VOG-L29 9.1.0.300(C432E232R1P1)","华为 P30 Pro"}
    };

    private LinearLayout listLayout;
    private TextView statusText;
    private EditText searchBox;
    private Handler ui;
    private Map<String, String[]> rules = new LinkedHashMap<String, String[]>();
    private List<ApplicationInfo> apps = new ArrayList<ApplicationInfo>();
    private Map<String, String> labels = new HashMap<String, String>();
    private String keyword = "";
    private boolean needReboot = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Handler(Looper.getMainLooper());

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(15), dp(18), dp(15), dp(8));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView title = new TextView(this);
        title.setText("改机面板");
        title.setTextSize(22);
        title.setTextColor(Color.BLACK);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleRow.addView(title);

        Button btnPerm = new Button(this);
        btnPerm.setText("权限");
        btnPerm.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try { startActivity(new Intent(MainActivity.this, PermissionActivity.class)); }
                catch (Throwable t) { toast("打开失败：" + t); }
            }
        });
        titleRow.addView(btnPerm);

        Button btnReboot = new Button(this);
        btnReboot.setText("重启");
        btnReboot.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { confirmReboot(); }
        });
        titleRow.addView(btnReboot);

        outer.addView(titleRow);

        statusText = new TextView(this);
        statusText.setTextSize(12);
        statusText.setTextColor(0xFF777777);
        statusText.setPadding(0, dp(6), 0, dp(8));
        statusText.setText("每个 App 可单独指定一套机型方案，互不影响。");
        outer.addView(statusText);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setPadding(0, 0, 0, dp(8));

        searchBox = new EditText(this);
        searchBox.setHint("搜索 App 名或包名");
        searchBox.setTextSize(13);
        searchBox.setSingleLine(true);
        searchBox.setInputType(InputType.TYPE_CLASS_TEXT);
        searchBox.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        searchBox.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(Editable s) {
                keyword = s.toString().trim().toLowerCase();
                render();
            }
        });
        topRow.addView(searchBox);

        Button reload = new Button(this);
        reload.setText("刷新");
        reload.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { loadApps(); loadRules(); }
        });
        topRow.addView(reload);

        outer.addView(topRow);

        ScrollView sv = new ScrollView(this);
        listLayout = new LinearLayout(this);
        listLayout.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listLayout);
        outer.addView(sv);

        setContentView(outer);

        loadApps();
        loadRules();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private void toast(final String s) {
        ui.post(new Runnable() { public void run() {
            Toast.makeText(MainActivity.this, s, Toast.LENGTH_SHORT).show(); } });
    }

    private String sh(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
            p.waitFor();
            StringBuilder sb = new StringBuilder();
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String l;
            while ((l = br.readLine()) != null) sb.append(l).append("\n");
            br.close();
            return sb.toString();
        } catch (Throwable t) { return ""; }
    }

    private boolean write(String path, String content) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "cat > " + path});
            OutputStream os = p.getOutputStream();
            os.write(content.getBytes("UTF-8"));
            os.flush();
            os.close();
            p.waitFor();
            return true;
        } catch (Throwable t) { return false; }
    }

    private void loadRules() {
        rules.clear();
        String content = sh("cat " + RULES + " 2>/dev/null");
        for (String line : content.split("\n")) {
            String t = line.trim();
            if (t.length() == 0 || t.startsWith("#")) continue;
            String[] p = t.split("\\|");
            if (p.length >= 12) rules.put(p[0], p);
        }
        ui.post(new Runnable() { public void run() { render(); } });
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        apps.clear();
        labels.clear();
        for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
            if (ai.packageName.equals("com.ifaker.panel")) continue;
            if (ai.packageName.equals(HOOKPKG)) continue;
            apps.add(ai);
            String lb;
            try { lb = pm.getApplicationLabel(ai).toString(); } catch (Throwable t) { lb = ai.packageName; }
            labels.put(ai.packageName, lb);
        }
        Collections.sort(apps, new Comparator<ApplicationInfo>() {
            public int compare(ApplicationInfo a, ApplicationInfo b) {
                String la = labels.get(a.packageName), lbb = labels.get(b.packageName);
                int c = la.compareToIgnoreCase(lbb);
                return c != 0 ? c : a.packageName.compareTo(b.packageName);
            }
        });
    }

    private void render() {
        listLayout.removeAllViews();
        List<ApplicationInfo> sorted = new ArrayList<ApplicationInfo>(apps);
        Collections.sort(sorted, new Comparator<ApplicationInfo>() {
            public int compare(ApplicationInfo a, ApplicationInfo b) {
                boolean ca = rules.containsKey(a.packageName);
                boolean cb = rules.containsKey(b.packageName);
                if (ca != cb) return ca ? -1 : 1;
                String la = labels.containsKey(a.packageName) ? labels.get(a.packageName) : a.packageName;
                String lb = labels.containsKey(b.packageName) ? labels.get(b.packageName) : b.packageName;
                int c = la.compareToIgnoreCase(lb);
                return c != 0 ? c : a.packageName.compareTo(b.packageName);
            }
        });
        int set = 0;
        int shown = 0;
        for (ApplicationInfo ai : sorted) {
            final String pkg = ai.packageName;
            String[] r = rules.get(pkg);
            if (r != null) set++;
            String label = labels.containsKey(pkg) ? labels.get(pkg) : pkg;
            if (keyword.length() > 0) {
                String hay = (label + " " + pkg).toLowerCase();
                if (hay.indexOf(keyword) < 0) continue;
            }
            shown++;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(6), dp(8), dp(6), dp(8));
            row.setBackgroundColor(r != null ? 0xFFF3FBF3 : 0xFFFFFFFF);

            TextView name = new TextView(this);
            name.setText(label + (r != null ? "   [" + r[1] + "]" : ""));
            name.setTextSize(15);
            name.setTextColor(r != null ? 0xFF137333 : Color.BLACK);

            TextView sub = new TextView(this);
            sub.setText(pkg + (r != null ? "\n序列号 " + r[9] + "   AndroidID " + r[10] : "\n未设置方案（该 App 读真机）"));
            sub.setTextSize(11);
            sub.setTextColor(0xFF888888);

            row.addView(name);
            row.addView(sub);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { openEditor(pkg); }
            });
            listLayout.addView(row);

            View div = new View(this);
            div.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
            div.setBackgroundColor(0xFFEEEEEE);
            listLayout.addView(div);
        }

        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText("没有匹配的 App，换个关键词试试");
            empty.setTextSize(13);
            empty.setTextColor(0xFF999999);
            empty.setPadding(dp(6), dp(20), 0, 0);
            listLayout.addView(empty);
        }

        setStatus("已配置 " + set + " 个 App（已置顶）" + (keyword.length() > 0 ? "，匹配 " + shown + " 个" : " / 共 " + apps.size() + " 个"));
    }

    private void setStatus(String s) {
        String extra = needReboot ? "\n⚠ 有改动需要重启手机才生效，点右上角「重启」" : "";
        statusText.setText(s + "\n每个 App 可单独指定一套机型方案，互不影响。" + extra);
        statusText.setTextColor(needReboot ? 0xFFCC5500 : 0xFF777777);
    }

    private void openEditor(final String pkg) {
        String[] cur = rules.get(pkg);

        ScrollView dialogScroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));

        TextView tip = new TextView(this);
        String lb = labels.containsKey(pkg) ? labels.get(pkg) : pkg;
        tip.setText(lb + "\n" + pkg);
        tip.setTextSize(11);
        tip.setTextColor(0xFF888888);
        box.addView(tip);

        final Spinner sp = new Spinner(this);
        String[] names = new String[TPL.length];
        for (int i = 0; i < TPL.length; i++) names[i] = TPL[i][7] + "  (" + TPL[i][0] + ")";
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, names);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(ad);
        if (cur != null) {
            for (int i = 0; i < TPL.length; i++) if (TPL[i][0].equals(cur[1])) sp.setSelection(i);
        }
        box.addView(sp);

        final EditText etSerial = new EditText(this);
        etSerial.setHint("序列号");
        etSerial.setTextSize(13);
        etSerial.setInputType(InputType.TYPE_CLASS_TEXT);
        etSerial.setText(cur != null ? cur[9] : "");
        box.addView(etSerial);

        final EditText etAid = new EditText(this);
        etAid.setHint("Android ID（16位十六进制）");
        etAid.setTextSize(13);
        etAid.setInputType(InputType.TYPE_CLASS_TEXT);
        etAid.setText(cur != null ? cur[10] : "");
        box.addView(etAid);

        final EditText etMac = new EditText(this);
        etMac.setHint("WiFi MAC（02:xx:xx:xx:xx:xx）");
        etMac.setTextSize(13);
        etMac.setInputType(InputType.TYPE_CLASS_TEXT);
        etMac.setText(cur != null ? cur[11] : "");
        box.addView(etMac);

        Button rnd = new Button(this);
        rnd.setText("随机填充");
        rnd.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Random r = new Random();
                etSerial.setText(genSerial(r));
                etAid.setText(genAid(r));
                etMac.setText(genMac(r));
                sp.setSelection(r.nextInt(TPL.length));
            }
        });
        box.addView(rnd);

        dialogScroll.addView(box);

        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle("给这个 App 指定方案");
        b.setView(dialogScroll);
        b.setPositiveButton("保存", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                int idx = sp.getSelectedItemPosition();
                String serial = etSerial.getText().toString().trim();
                String aid = etAid.getText().toString().trim();
                String mac = etMac.getText().toString().trim();
                if (serial.length() == 0) serial = genSerial(new Random());
                if (aid.length() == 0) aid = genAid(new Random());
                if (mac.length() == 0) mac = genMac(new Random());
                saveRule(pkg, idx, serial, aid, mac);
            }
        });
        b.setNeutralButton("清除该 App", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { clearRule(pkg); }
        });
        b.setNegativeButton("取消", null);
        b.show();
    }

    private String genSerial(Random r) {
        return "8CVN" + String.format("%05d", r.nextInt(100000))
               + String.format("%05d", r.nextInt(100000))
               + "R" + String.format("%02d", r.nextInt(100));
    }

    private String genAid(Random r) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) sb.append(String.format("%04x", r.nextInt(65536)));
        return sb.toString();
    }

    private String genMac(Random r) {
        return String.format("02:%02x:%02x:%02x:%02x:%02x",
            r.nextInt(256), r.nextInt(256), r.nextInt(256), r.nextInt(256), r.nextInt(256));
    }

    private String buildLine(String pkg, int idx, String serial, String aid, String mac) {
        String[] t = TPL[idx];
        return pkg + "|" + t[0] + "|" + t[1] + "|" + t[2] + "|" + t[3] + "|" + t[4] + "|" + t[0]
             + "|" + t[5] + "|" + t[6] + "|" + serial + "|" + aid + "|" + mac;
    }

    /** 把包名写入 LSPosed 注入名单；返回 true 表示数据库被改过、需要重启 */
    private boolean ensureScope(String pkg) {
        String dir = getFilesDir().getAbsolutePath();
        String local = dir + "/lsp.db";
        sh("rm -f " + local + " " + local + "-wal " + local + "-shm");
        sh("cp -f " + LSPDB + " " + local + " && chmod 666 " + local);
        File f = new File(local);
        if (!f.exists() || f.length() == 0) return false;

        boolean changed = false;
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(local, null, SQLiteDatabase.OPEN_READWRITE);
            int mid = -1;
            Cursor c = db.rawQuery("select mid from modules where module_pkg_name=?", new String[]{HOOKPKG});
            if (c.moveToFirst()) mid = c.getInt(0);
            c.close();
            if (mid < 0) {
                String apkPath = "";
                try {
                    apkPath = getPackageManager().getApplicationInfo(HOOKPKG, 0).sourceDir;
                } catch (Throwable t) {}
                db.execSQL("insert into modules(module_pkg_name, apk_path, enabled) values(?,?,1)",
                           new Object[]{HOOKPKG, apkPath});
                c = db.rawQuery("select mid from modules where module_pkg_name=?", new String[]{HOOKPKG});
                if (c.moveToFirst()) mid = c.getInt(0);
                c.close();
                changed = true;
            }
            if (mid >= 0) {
                db.execSQL("update modules set enabled=1 where mid=?", new Object[]{mid});
                c = db.rawQuery("select 1 from scope where mid=? and app_pkg_name=? and user_id=0",
                                new String[]{String.valueOf(mid), pkg});
                boolean has = c.moveToFirst();
                c.close();
                if (!has) {
                    db.execSQL("insert into scope(mid, app_pkg_name, user_id) values(?,?,0)",
                               new Object[]{mid, pkg});
                    changed = true;
                }
            }
        } catch (Throwable t) {
            return false;
        } finally {
            if (db != null) { try { db.close(); } catch (Throwable t) {} }
        }

        if (changed) {
            String stamp = "/data/local/tmp/lsp_old";
            sh("mv -f " + LSPDB + "-wal " + stamp + "_wal 2>/dev/null; mv -f " + LSPDB + "-shm " + stamp + "_shm 2>/dev/null");
            sh("cp -f " + local + " " + LSPDB);
            sh("chmod 600 " + LSPDB + "; chown root:root " + LSPDB);
            sh("rm -f " + local + " " + local + "-wal " + local + "-shm");
        }
        return changed;
    }

    private void saveRule(final String pkg, final int idx, final String serial, final String aid, final String mac) {
        final String line = buildLine(pkg, idx, serial, aid, mac);
        toast("保存中…");
        new Thread(new Runnable() {
            public void run() {
                boolean scopeChanged = ensureScope(pkg);

                String content = sh("cat " + RULES + " 2>/dev/null");
                StringBuilder out = new StringBuilder();
                boolean replaced = false;
                for (String l : content.split("\n")) {
                    String t = l.trim();
                    if (t.length() > 0 && !t.startsWith("#") && t.split("\\|")[0].equals(pkg)) {
                        out.append(line).append("\n");
                        replaced = true;
                    } else if (t.length() > 0) {
                        out.append(t).append("\n");
                    }
                }
                if (!replaced) out.append(line).append("\n");
                boolean ok = write(RULES, out.toString());
                sh("chmod 644 " + RULES);
                sh("if [ -f " + LIVE + " ]; then mount --bind " + RULES + " " + LIVE + " 2>&1; fi");
                sh("am force-stop " + pkg);
                if (scopeChanged) needReboot = true;

                ui.post(new Runnable() { public void run() {
                    loadRules();
                    if (!ok) {
                        toast("保存失败，检查 root 授权");
                    } else if (scopeChanged) {
                        toast("已加入注入名单，点右上角「重启」后生效");
                    } else {
                        toast("已保存，重启该 App 即生效");
                    }
                } });
            }
        }).start();
    }

    private void clearRule(final String pkg) {
        new Thread(new Runnable() {
            public void run() {
                String content = sh("cat " + RULES + " 2>/dev/null");
                StringBuilder out = new StringBuilder();
                for (String l : content.split("\n")) {
                    String t = l.trim();
                    if (t.length() > 0 && !t.startsWith("#") && t.split("\\|")[0].equals(pkg)) continue;
                    if (t.length() > 0) out.append(t).append("\n");
                }
                write(RULES, out.toString());
                sh("chmod 644 " + RULES);
                sh("if [ -f " + LIVE + " ]; then mount --bind " + RULES + " " + LIVE + " 2>&1; fi");
                sh("am force-stop " + pkg);
                ui.post(new Runnable() { public void run() {
                    loadRules();
                    toast("已清除，该 App 恢复正常");
                } });
            }
        }).start();
    }

    private void confirmReboot() {
        new AlertDialog.Builder(this)
            .setTitle("重启手机")
            .setMessage(needReboot ? "有新的注入名单需要重启后才能生效，确定现在重启？" : "确定现在重启手机？")
            .setPositiveButton("重启", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    needReboot = false;
                    toast("正在重启…");
                    new Thread(new Runnable() { public void run() { sh("reboot"); } }).start();
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }
}