package com.ifaker.panel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** IMEI / MEID / 序列号 读取权限管控页 */
public class PermissionActivity extends Activity {

    private static final String PERM = "android.permission.READ_PHONE_STATE";
    private static final String GRANT_TRUE = "android.permission.READ_PHONE_STATE: granted=true";

    private LinearLayout listLayout;
    private TextView statusText;
    private Handler ui;
    private String keyword = "";
    /** 每项：{pkg, label, granted("1"/"0"), system("1"/"0")} */
    private List<String[]> items = new ArrayList<String[]>();
    private boolean scanning = false;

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
        title.setText("IMEI 权限管控");
        title.setTextSize(22);
        title.setTextColor(Color.BLACK);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleRow.addView(title);

        Button btnAll = new Button(this);
        btnAll.setText("全部禁止");
        btnAll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { confirmRevokeAll(); }
        });
        titleRow.addView(btnAll);

        outer.addView(titleRow);

        statusText = new TextView(this);
        statusText.setTextSize(12);
        statusText.setTextColor(0xFF777777);
        statusText.setPadding(0, dp(6), 0, dp(8));
        outer.addView(statusText);

        TextView tip = new TextView(this);
        tip.setText("Android 9 上，持有「电话状态」权限的 App 就能读 IMEI / MEID / 序列号。禁止后这些 App 只能读到空值，随时可恢复。");
        tip.setTextSize(11);
        tip.setTextColor(0xFF999999);
        tip.setPadding(0, 0, 0, dp(8));
        outer.addView(tip);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setPadding(0, 0, 0, dp(8));

        EditText searchBox = new EditText(this);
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
            public void onClick(View v) { load(); }
        });
        topRow.addView(reload);

        outer.addView(topRow);

        ScrollView sv = new ScrollView(this);
        listLayout = new LinearLayout(this);
        listLayout.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listLayout);
        outer.addView(sv);

        setContentView(outer);
        load();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private void toast(final String s) {
        ui.post(new Runnable() { public void run() {
            Toast.makeText(PermissionActivity.this, s, Toast.LENGTH_SHORT).show(); } });
    }

    /** 先读完输出再 waitFor，避免大输出把管道堵死 */
    private String sh(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
            StringBuilder sb = new StringBuilder();
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String l;
            while ((l = br.readLine()) != null) sb.append(l).append('\n');
            br.close();
            p.waitFor();
            return sb.toString();
        } catch (Throwable t) { return ""; }
    }

    private void setStatusText(final String s) {
        ui.post(new Runnable() { public void run() { statusText.setText(s); } });
    }

    private void load() {
        if (scanning) return;
        scanning = true;
        setStatusText("正在读取系统权限状态…");
        new Thread(new Runnable() { public void run() {
            PackageManager pm = getPackageManager();
            List<PackageInfo> all = new ArrayList<PackageInfo>();
            try {
                all = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
            } catch (Throwable t) {}

            String dump = sh("dumpsys package");
            java.util.Set<String> grantedSet = dump.length() > 1000
                    ? buildGrantedSet(dump) : null;

            List<String[]> cand = new ArrayList<String[]>();
            for (PackageInfo pi : all) {
                String pkg = pi.packageName;
                if (pkg.equals("com.ifaker.panel") || pkg.equals("com.ifaker.hook")) continue;

                boolean g;
                if (grantedSet != null) {
                    // 以系统真实授权记录为准（共享 uid 的包也会出现在这里）
                    g = grantedSet.contains(pkg);
                } else {
                    g = pm.checkPermission(PERM, pkg) == PackageManager.PERMISSION_GRANTED;
                }

                boolean asks = false;
                String[] req = pi.requestedPermissions;
                if (req != null) for (String s : req) if (PERM.equals(s)) { asks = true; break; }
                // 自己没申请、但共享 uid 里已被授予的包同样能读，必须列出来
                if (!asks && !g) continue;

                String lb = pkg;
                try {
                    ApplicationInfo ai = pi.applicationInfo != null ? pi.applicationInfo : pm.getApplicationInfo(pkg, 0);
                    lb = pm.getApplicationLabel(ai).toString();
                } catch (Throwable t) {}
                boolean sys = pi.applicationInfo != null
                        && (pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                cand.add(new String[]{pkg, lb, g ? "1" : "0", sys ? "1" : "0", asks ? "1" : "0"});
            }

            items = cand;
            scanning = false;
            ui.post(new Runnable() { public void run() { render(); } });
        } }).start();
    }

    /** 从每一条 granted=true 行反推所属包名，避免同包多段导致漏判 */
    private java.util.Set<String> buildGrantedSet(String dump) {
        java.util.Set<String> set = new java.util.HashSet<String>();
        int i = 0;
        while ((i = dump.indexOf(GRANT_TRUE, i)) >= 0) {
            int p = dump.lastIndexOf("Package [", i);
            if (p >= 0) {
                int e = dump.indexOf("]", p);
                if (e > p) set.add(dump.substring(p + 9, e).trim());
            }
            i += GRANT_TRUE.length();
        }
        return set;
    }

    /** 单包复查，比全量 dump 快 */
    private boolean isGranted(String pkg) {
        String out = sh("dumpsys package " + pkg + " 2>/dev/null | grep 'READ_PHONE_STATE: granted'");
        return out.indexOf("granted=true") >= 0;
    }

    private void render() {
        listLayout.removeAllViews();
        List<String[]> sorted = new ArrayList<String[]>(items);
        Collections.sort(sorted, new Comparator<String[]>() {
            public int compare(String[] a, String[] b) {
                boolean ga = "1".equals(a[2]), gb = "1".equals(b[2]);
                if (ga != gb) return ga ? -1 : 1;
                int c = a[1].compareToIgnoreCase(b[1]);
                return c != 0 ? c : a[0].compareTo(b[0]);
            }
        });

        int grantedCount = 0, total = items.size(), shown = 0, asksCount = 0;
        for (String[] it : items) {
            if ("1".equals(it[2])) grantedCount++;
            if (it.length > 4 && "1".equals(it[4])) asksCount++;
        }

        for (final String[] it : sorted) {
            final String pkg = it[0];
            final String label = it[1];
            final boolean granted = "1".equals(it[2]);
            final boolean sys = "1".equals(it[3]);

            if (keyword.length() > 0) {
                String hay = (label + " " + pkg).toLowerCase();
                if (hay.indexOf(keyword) < 0) continue;
            }
            shown++;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(dp(6), dp(8), dp(6), dp(8));
            row.setBackgroundColor(granted ? 0xFFFFF6F6 : 0xFFF4F9F4);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView name = new TextView(this);
            name.setText(label);
            name.setTextSize(15);
            name.setTextColor(granted ? 0xFFB00020 : 0xFF137333);

            TextView sub = new TextView(this);
            sub.setText(pkg + "\n" + (sys ? "系统应用" : "第三方应用")
                    + (granted ? "   可读 IMEI" : "   已禁止读取"));
            sub.setTextSize(11);
            sub.setTextColor(0xFF888888);

            col.addView(name);
            col.addView(sub);
            row.addView(col);

            Button act = new Button(this);
            act.setText(granted ? "禁止" : "启用");
            act.setTextSize(12);
            act.setMinWidth(dp(64));
            act.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { toggle(pkg, label, granted); }
            });
            row.addView(act);

            listLayout.addView(row);

            View div = new View(this);
            div.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
            div.setBackgroundColor(0xFFEEEEEE);
            listLayout.addView(div);
        }

        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText(scanning ? "读取中…" : "没有匹配的 App");
            empty.setTextSize(13);
            empty.setTextColor(0xFF999999);
            empty.setPadding(dp(6), dp(20), 0, 0);
            listLayout.addView(empty);
        }

        statusText.setText("现在能读 IMEI 的 App：" + grantedCount + " 个（红色置顶）  /  申请过该权限 " + asksCount
                + " 个" + (keyword.length() > 0 ? "，匹配 " + shown + " 个" : ""));
    }

    private void toggle(final String pkg, final String label, final boolean currentlyGranted) {
        final boolean revoke = currentlyGranted;
        new Thread(new Runnable() { public void run() {
            sh((revoke ? "pm revoke " : "pm grant ") + pkg + " " + PERM);
            boolean now = isGranted(pkg);
            boolean ok = revoke ? (!now) : now;
            for (String[] it : items) {
                if (it[0].equals(pkg)) it[2] = now ? "1" : "0";
            }
            ui.post(new Runnable() { public void run() {
                render();
                toast(ok
                        ? (revoke ? (label + " 已禁止读取 IMEI") : (label + " 已恢复读取"))
                        : "操作失败，系统可能固定了该权限");
            } });
        } }).start();
    }

    private void confirmRevokeAll() {
        int n = 0;
        for (String[] it : items) if ("1".equals(it[2])) n++;
        if (n == 0) { toast("当前没有可撤的 App"); return; }
        new AlertDialog.Builder(this)
            .setTitle("全部禁止读取 IMEI")
            .setMessage("将撤销 " + n + " 个 App 的电话状态权限，其中包含短信、华为账号、系统更新等系统应用。\n\n"
                    + "短信/云服务/系统更新的部分功能可能受影响，不影响打电话和上网。随时可以在这里恢复。")
            .setPositiveButton("全部禁止", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { revokeAll(); }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void revokeAll() {
        final List<String> targets = new ArrayList<String>();
        for (String[] it : items) if ("1".equals(it[2])) targets.add(it[0]);
        toast("正在处理 " + targets.size() + " 个…");
        new Thread(new Runnable() { public void run() {
            int done = 0;
            for (String pkg : targets) {
                sh("pm revoke " + pkg + " " + PERM);
                boolean now = isGranted(pkg);
                if (!now) done++;
                for (String[] it : items) if (it[0].equals(pkg)) it[2] = now ? "1" : "0";
            }
            final int okn = done;
            ui.post(new Runnable() { public void run() {
                render();
                toast("已禁止 " + okn + " / " + targets.size() + " 个");
            } });
        } }).start();
    }
}
