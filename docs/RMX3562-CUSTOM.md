# RMX3562 深度定制草案（iDroid v0.7）—— App 特权化 & root

> 基线 `591e8c9`（v0.7），分支 `rmx3562`。
> 目标：**App 用 root 变成“系统级/特权 App”**：读更多、后台不被杀、能替 Android 做事；
> **不做 CPU/GPU 调参面板**（本机已有 Magisk 模块在做）。App UI 保持静态、精简、无动画。

## 1. 现状（v0.7 已经有的）

| 能力 | 现状 | 缺什么 |
|---|---|---|
| 后台运行 | `BackgroundService` 前台服务 + “iOS is running”通知（#649） | 没有 root 级保活 |
| phantom 进程 | 首启引导用户 adb 设置；本机已是 `settings_enable_monitor_phantom_procs=false`、`max_phantom_processes=2147483647` | App 不能自己设（无 root） |
| 电池优化 | 引导 `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 没有 deviceidle/appops/standby 自动白名单 |
| 读取信息 | Android 公开 API（电池/显示/传感器/网络/Surface） | 读不到 `/proc`、`/sys`、`dumpsys`、其他进程、logcat、SELinux |
| 系统操作 | 无 | 不能 mount/bind、iptables、chown/chcon、改 guest root、热替换库 |
| 进程优先级 | 普通 App | `oom_score_adj` 不能设负值、不能进 top-app cpuset |

本机 root：Magisk/KernelSU（`/data/adb`，多个模块），SELinux Enforcing；
`surfaceflinger` 这类系统进程的 `oom_score_adj=-1000`、cpuset=`/foreground`。
已有 Magisk 模块：`dimensity_8100_9000_cpuhvfs`（CPU 降压）、`dimensity_hybrid_governor`（GPU 混合调速）——
**CPU/GPU 调参不再做**，App 只负责特权、保活、读取和 guest root。

## 2. root 能给 App 什么（按价值排序）

### 2.1 保活：让 App 和 guest 不被 LMK/Doze 杀

- `echo -1000 > /proc/<pid>/oom_score_adj`（App 主进程 + 每个 guest 进程/线程）。
- 放进 `top-app` cpuset：`/dev/cpuset/top-app/cgroup.procs`（或 `tasks`，按 cgroup v1/v2 实测）。
- `renice -20 -p <pid>`（可选，谨慎）。
- `dumpsys deviceidle whitelist +dev.dogsdoge.cocoon`。
- `cmd appops set dev.dogsdoge.cocoon RUN_ANY_IN_BACKGROUND allow`。
- `am set-standby-bucket dev.dogsdoge.cocoon active`（命令按本机实测）。
- `settings put global settings_enable_monitor_phantom_procs false`。
- `device_config put activity_manager max_phantom_processes 2147483647`。
- `settings put global cached_apps_freezer disabled`（本机已 disabled）。
- 前台服务 + 通知（已有）；root helper 做 watchdog：App 被杀后 `am start` 拉回（可选开关）。

### 2.2 读取：比普通 App 多一个世界

- `/proc`：所有进程的 cmdline/stat/status/maps/oom_score/cpuset、中断、压力（PSI）。
- `/sys`：CPU/GPU 频率、热区、devfreq、内存、zram、IO、显示。
- `dumpsys`：battery、thermalservice、display、activity、package、meminfo、SurfaceFlinger。
- `logcat` 全部 buffer、`dmesg`、`getprop`、`settings`、`device_config`。
- 其他 App 的包信息/运行状态（`pm list packages -U`、`dumpsys package`）。
- `getenforce`、`ls -Z`、SELinux 上下文；`ip`/`ss`/`iptables`；存储/挂载。
- 可以做只读“诊断面板”（不是调参）：SoC/温度/PSI/guest 进程树/GPU client/帧率/网络。

### 2.3 和 Android 平起平坐：真正“系统级”的两条路

1. **Magisk/KernelSU 模块 priv-app（推荐）**：
   - systemless overlay 把我们的 APK 放进 `/system/priv-app/iDroid/`，加 `privapp-permissions` XML。
   - 获得 `signature|privileged` 权限（部分隐藏 API/系统权限），仍是自己的 UID，但权限等级高于普通 App。
   - 开机由 Magisk 挂载；App 更新通过模块更新，数据/root 不丢。
2. **Root Helper 守护进程（必需）**：
   - `idroid-rootd` 由 Magisk `service.d` 开机启动，root 运行，监听 App 数据目录里的 Unix socket。
   - App 通过固定 API 请求：`protect`（oom/cpuset/whitelist）、`read`（白名单路径/dumpsys）、
     `guest`（启动/停止/overlay/热替换库）、`net`（iptables/DNS）、`log`（logcat/dmesg）。
   - socket 权限 0600，校验 peer UID + 包签名；**不做任意 shell**，只暴露固定命令。
   - 比 App 里临时 `su -c` 稳：开机即生效、App 被杀也活着、可 watchdog 拉回。

### 2.4 系统级操作（root helper 能做，普通 App 不能）

- guest root：identity/registry/launchd/daemons/相机/音频、overlay、`chown/chmod/chcon`、备份/恢复。
- 热替换 `libikernel.so`/`libgpuhost.so`/guest bundle（不重装 APK）。
- 挂载/绑定/overlayfs（只读分区、数据目录）；SELinux 上下文。
- 网络：iptables、DNS、端口、`nsenter`（本机 nsenter 进 init 命名空间受限，需在 init 命名空间的服务里做）。
- 进程：freeze/renice/kill、oom_score、cgroup 迁移、后台 App 管理。
- `am/pm/wm/settings/device_config/cmd/service call` 等系统命令。

## 3. App UI：精简到“状态 + 保活 + 日志”

原则：**静态、单页、无动画、深色、大行距**。不做 CPU/GPU 调参。

### 3.1 页面（从上到下）

1. **状态**：机型、root ✓、helper ✓、保护状态（oom/cpuset/whitelist）、guest 是否在跑、FPS、CPU/GPU/皮肤温度、内存/PSI。
2. **保活**：一个开关「后台保护」（root helper 应用 2.1 的全部项）；一个「被杀后自动拉回」开关（watchdog）。
3. **iDroid**：启动/停止、安装 IPA、日志。
4. **诊断**（只读，折叠）：进程树、GPU client/帧率、温度/PSI、SELinux、网络、存储、`dumpsys` 摘要。
5. **高级**（只读）：root helper 版本、Magisk 模块状态、配置导出。

去掉：启动 SVG 动画、页面切换动画、装饰卡片、CPU/GPU 调参滑条。
保留：更新检查、日志分享（折叠）。

### 3.2 实现

- `RmxControlActivity`（或精简版 `SettingsActivity`）：复用现有 `Ui.row/group/switchRow` 静态列表。
- `BootAnimation` 改静态文本 + 进度；`overridePendingTransition(0,0)`。
- `PrivilegeStatus`：读 helper 状态并显示；未授权时显示“授予 root”。
- `BackgroundService` 保留；root helper 负责硬保活。

## 4. Root Helper 设计（核心）

- 名字：`idroid-rootd`。
- 安装：Magisk/KernelSU 模块 `idroid-rmx3562`：
  - `module.prop`、`service.d/rootd.sh`（启动 helper、设 oom/whitelist）、`system/priv-app/iDroid/`（可选特权 App）。
- 启动：开机由 Magisk `service.d` 启动；崩溃由 init/脚本拉起。
- 通信：`/data/data/dev.dogsdoge.cocoon/files/rootd.sock`（0600，owner=App UID）或抽象 socket；App 校验 helper 返回的 nonce。
- 协议：JSON 行（`{"cmd":"protect"}`），固定命令表；参数只接受数字/枚举/白名单路径；拒绝任意 shell。
- 权限：root（uid 0）；每次执行记录到 `files/rootd.log`。
- 保活：helper 自己由 Magisk 守护（`service.d` 循环/`inotify`），App 被杀时按开关 `am start`。
- 安全：不暴露网络端口；不写充电/电压/温控保护；selinux 不设 permissive；文件操作有白名单。

## 5. 特权 App（可选但推荐）

- 模块 `system/priv-app/iDroid/iDroid.apk` + `etc/permissions/privapp-permissions-dev.dogsdoge.cocoon.xml`。
- 白名单权限：`READ_LOGS`、`DUMP`、`PACKAGE_USAGE_STATS`、`WRITE_SECURE_SETTINGS`、
  `MANAGE_ACTIVITY_TASKS`（如可用）、`FOREGROUND_SERVICE` 等。
- 效果：App 能直接读部分系统状态/隐藏 API；root helper 补足剩余。
- 代价：模块更新、首次安装需要 Magisk 挂载 + 重启；不是平台签名，拿不到 `signature` 级权限。
- 注意：普通 APK 和 priv-app 同包名只能留一个；建议从第一天就用模块方式装。

## 6. Guest root（配置融入）

- `devices/rmx3562/`：`device.json` + `overlay/`（identity、prefs、launchd、daemons、camera、audio）。
- `fwprep overlay -root <root> -profile device.json -files overlay/`：写 identity/panel、复制文件、只在缺失时写 prefs。
- `GuestFiles.install` 每次启动调用；`fwprep install` 末尾也调用（真正融入 root）。
- 面板：`--panel 1080x2412@394`；`PhoneDisplay` 按 1080×2412 重算 points/height（360 pt × 3）。
- 默认：Reduce Motion/Transparency=1、纯色壁纸、widget 关闭、2x 渲染可选、60 Hz 默认（可切 120）。
- root helper 负责 `chown/chmod/chcon`、备份/恢复、热替换库。

## 7. 上游 / 构建

- `upstream-0.7` 只读；`rmx3562` = 上游 + 小提交；`devices/rmx3562/`、`idroid-rootd`、UI 是新文件。
- 上游更新：API 取 SHA → `git fetch origin <sha>` → `git rebase`。
- CI：Ubuntu 交叉编译（官方 v0.7 的 guest/GPU 预编译件 + 我们编 ikernel/fwprep/app），固定 keystore。
- App 已删，root 需重新下载（~11 GB）；签名从第一天就是我们的。

## 8. 里程碑

- R0：root helper 骨架 + 保护（oom/cpuset/whitelist）+ 状态页。
- R1：只读诊断面板（proc/sys/dumpsys/logcat）。
- R2：guest root overlay/identity/panel + 热替换库。
- R3：精简 App UI（无动画）+ 保活开关 + watchdog。
- R4：可选 priv-app 模块 + 上游 rebase。

## 9. 风险 / 边界

1. root 管理器路径/授权方式（Magisk/KernelSU）需在真机实测；App 不能假设 `su` 一定在 PATH。
2. `oom_score_adj=-1000` 能大幅降低被 LMK 杀的概率，但不能保证 100%；watchdog 是兜底。
3. `deviceidle/appops/standby` 命令在不同 Android 版本/厂商可能不同，需实测。
4. priv-app 需要 Magisk 模块 + 重启；平台签名权限拿不到。
5. `nsenter` 进 init 命名空间在本机受限；需要时把 helper 放进 init 命名空间（service.d）做。
6. 用户仍可手动 force-stop/卸载；除非设 device owner（不建议）。
7. 保活会增加内存/耗电；默认只开“前台服务 + oom 保护”，watchdog 可选。
8. 不碰充电/电压/温控保护；CPU/GPU 调参交给已有 Magisk 模块。
