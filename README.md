# ifaker — Android 9 按 App 独立身份伪装

一套跑在 **Magisk 23 + Riru / LSPosed** 上的改机工具。和常见改机模块最大的区别是：**身份是按 App 单独分配的，不做全局伪装**。

同一个手机上，App A 可以伪装成华为 P30，App B 可以是 Mate 20 Pro，App C 保持真机，彼此互不影响。

---

## 为什么不做全局伪装

全局改 `ro.product.model` / `ro.build.fingerprint` 是整机生效的：社交、支付、电商、系统组件会同时看到同一个新身份。这种"所有 App 一起换机"的行为本身就很容易被风控命中。

本项目的 hook 只在**被明确指定的 App 进程内**生效，未配置的 App 完全不受影响，读到的仍是真机值。

## 组件

| 文件 | 作用 |
| --- | --- |
| `apk/ifaker-hook.apk` | LSPosed 模块。在目标 App 进程内改写 `Build.MODEL/BRAND/DEVICE/BOARD/MANUFACTURER/PRODUCT/FINGERPRINT/DISPLAY`、`SystemProperties.get`（ro.product.* / ro.build.fingerprint / ro.serialno）、`Build.getSerial()`、`Settings.Secure.getString("android_id")`、`WifiInfo.getMacAddress()` |
| `apk/panel-4.0.apk` | 改机面板。搜索 App → 选机型 → 随机生成序列号 / Android ID / MAC → 保存规则；保存时自动把该 App 写进 LSPosed 注入名单，并提供一键重启 |
| `apk/ids-checker.apk` | 身份查看器。装在被测 App 之外，用来看"现在这台机器对某个 App 呈现的是什么值" |
| `module/identity_faker_v2.1.zip` | Magisk 模块。把规则文件通过 Magisk overlay 挂到 `/system/etc/ifaker_rules.conf`（system 为 erofs 只读也能用）；自带的全局伪装脚本默认关闭 |
| `module/identity_faker_v2.zip` | 早期版本，带全局随机化脚本，仅作参考 |

## 运行环境

- Android 9 / API 28（Android 10+ 的设备标识符限制不同，未适配）
- Magisk 23.0（**无 Zygisk**）
- Riru v26.1.7 + LSPosed v1.9.2（riru 版）
- system 分区只读、erofs 也可用（走 Magisk overlay，不需要 remount）

## 安装

1. Magisk 刷入 `module/identity_faker_v2.1.zip`，重启。
2. 安装 `apk/ifaker-hook.apk`，在 LSPosed 里启用该模块。**不需要手动勾选作用域**，面板写完规则会自动把目标 App 加进注入名单。
3. 安装 `apk/panel-4.0.apk`，授予 root。
4. （可选）安装 `apk/ids-checker.apk` 用于自测。

## 使用

1. 打开面板，顶部搜索框按 App 名或包名找目标 App。
2. 点开该 App → 选择机型模板 → 点「随机填充」生成序列号 / Android ID / MAC，或手工填写。
3. 点「保存」。规则写入后目标 App 会被 force-stop，重新打开即读到新值。
4. 首次给某个 App 配方案时，它会被加入 LSPosed 注入名单，**此时需要点右上角「重启」**。之后再改这个 App 的规则就不需要重启了。

已配置过的 App 会自动置顶并显示绿色，方便后续查哪些 App 已经改过。

## 规则文件

持久层：`/data/adb/modules/identity_faker/system/etc/ifaker_rules.conf`
生效层：`/system/etc/ifaker_rules.conf`（由 Magisk overlay 在重启后生成；面板保存时用 `mount --bind` 热更新）

每行格式，`|` 分隔 12 个字段：

```
包名|MODEL|BRAND|DEVICE|BOARD|MANUF|PRODUCT|FINGERPRINT|DISPLAY|SERIAL|ANDROID_ID|WIFIMAC
```

示例：

```
com.example.demo|ELE-L29|HUAWEI|HWELE|ELE|HUAWEI|ELE-L29|HUAWEI/ELE-L29/HWELE:9/HUAWEIELE-L29/203C432R1:user/release-keys|ELE-L29 9.1.0.300(C432E232R1P1)|8CVN0000000000R00|0123456789abcdef|02:00:00:00:00:01
```

`#` 开头为注释。命中规则的 App 走伪装，未命中的 App hook 直接返回，不做任何干预。

## IMEI 权限管控

`panel-4.0.apk` 里还有一个独立入口「权限」，用来管理 `android.permission.READ_PHONE_STATE`。

Android 9 上只要有这个权限，App 就能读 `getImei()` / `getMeid()` / `Build.getSerial()`，没有更严格的 device identifier 限制。所以这张清单等于「哪些 App 能看到你的 IMEI」。页面按真实授权状态列出所有持有者，可逐个「禁止」或「全部禁止」，通过 `su -c pm revoke` 即时生效；点「启用」可恢复。

![权限管控](docs/permission-page.png)

![规则置顶](docs/pinned-rules.png)

## 构建

面板与查看器是纯代码 UI（无资源文件），构建链：

- `javac`（JDK 8）编译 `-source 8 -target 8 -bootclasspath <android.jar>`
- `d8` 生成 dex（`--min-api 26`）
- `aapt2 link` 生成基础 apk，再把 `classes.dex` 塞进去
- `zipalign -f -p 4`
- `apksigner`（需 JDK 17 运行）

`source/panel/build.ps1` 是一键构建脚本，把里面的 JDK / Android SDK / keystore 路径改成你自己的即可。

hook 模块编译需要 `source/hook/stub.jar`（已附带的最小 Xposed API 桩），编译 `src` 下全部 java，打包时把 `assets/xposed_init` 一起放进 apk。

## 已知限制

- **不修改 IMEI / MEID**。这两个值由基带层提供，在用户态改不可靠，且会影响通话；需要隐藏时用上面的权限管控页。
- 仅适配 Android 9。Zygisk 系方案（Device Emulator 等）要求 Android 10+，与本机 Magisk 23 也不兼容。
- 修改规则后对已经运行的进程无效，需要 force-stop 目标 App 或重启。
- 所有系统级写操作依赖 root。

## 免责声明

本项目仅用于学习 Xposed / LSPosed 原理和在自有设备上做兼容性测试。

请勿用于绕过平台风控、批量注册账号、伪造交易主体或其他违反服务条款与法律法规的用途。使用产生的任何后果由使用者自行承担。
