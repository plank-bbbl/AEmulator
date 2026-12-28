<div align="center">

<img src="docs/assets/logo.png" width="128" alt="Android16VM logo"/>

# Android16VM

**在现代手机上运行 Android 16 虚拟机，带 KSU Root 模式。免 root 宿主、免电脑。**

*Fork of [AEmulator](https://github.com/uxazu/aemulator)（GPL-3.0），基于原 SENSES 模拟器引擎。*

[![License](https://img.shields.io/badge/license-GPL--3.0-3D5AFE?style=for-the-badge)](LICENSE)
[![Android](https://img.shields.io/badge/host-Android%208.0%2B%20arm64-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/plank-bbbl/AEmulator/releases)
[![Guest](https://img.shields.io/badge/guest-Android%2016%20(API%2036)-FF6D00?style=for-the-badge)](https://github.com/plank-bbbl/AEmulator/releases)

</div>

---

Android16VM 把真实的 Android 系统镜像直接跑在普通 APP 里：导入 Android 16 的 GSI、Google factory image 或其它固件文件，guest 的 arm64 程序在手机 CPU 上原生运行，binder 由引擎模拟，图形走手机 GPU，声音走 Android 音频栈。继承上游的 Android 2.3–17 支持，32 位老固件走 patched QEMU。

> APK 只含虚拟机软件，不含 Android 16 系统镜像。镜像需自行准备（GSI / factory image / 固件包），导入后使用。

## ✨ 功能

- **Android 16（API 36）guest**：导入 GSI、factory `.tgz`、`system.img`、OTA `system.new.dat.br`、CWM/TWRP ZIP、Odin `.tar.md5` 等格式
- **KSU Root 模式**（每个虚拟机单独开关）：guest 内 `su` / `ksud` 以 guest uid 0 运行，自动建 `/data/adb/ksu`、`/data/adb/modules` 目录，模块的 `post-fs-data.sh` / `service.sh` / `boot-completed.sh` 开机自动执行
- 硬件图形（GL bridge）、声音、触摸/多点触摸、网络（含现代 TLS 代理）
- 共享存储卡文件夹，放 APK、音乐、照片
- Material 3 界面，18 种语言（含简体中文）
- 免费开源，GPL-3.0

## 🔐 KSU Root 模式说明

guest 没有自己真实的内核（binder 和 guest uid 由引擎模拟），所以 KernelSU 的内核模块在这里加载不了。KSU Root 模式是用户空间等价实现：

- 开关位置：虚拟机设置 → 高级 → **KSU Root 模式**（也可设为新虚拟机默认值：APP 设置 → 默认设置）。下次启动生效。
- 开启后 guest 内有 `/system/bin/su`、`/system/xbin/su`、`/data/adb/ksu/bin/ksud`；引擎在 exec `su`/`ksud` 时把 guest uid 提为 0，所以 `su -c id` 显示 `uid=0(root)`。
- 模块：解压到 `/data/adb/modules/<模块id>/`，开机自动跑脚本。`ksud module list` 查看模块。
- 属性：`ro.android16vm.ksu=1`、`persist.ksu.enabled=1`。
- 关闭后自动移除我们装的 su/ksud，`/data/adb` 内容保留。固件自带的 su 不会被覆盖。
- 宿主手机不会被 root，root 只存在于 guest 内。KernelSU 管理器 APP 的内核检测在 guest 里过不了，这是预期行为。

## 🚀 快速开始

1. 从 [Releases](https://github.com/plank-bbbl/AEmulator/releases) 下载 APK 安装（包名 `app.android16vm`，可与上游 AEmulator 共存）。
2. 准备 Android 16 镜像（GSI 或 factory image）下载到手机。
3. 打开 Android16VM → **添加固件**，选文件导入（几分钟）。
4. 需要 root 就先在虚拟机设置里开 **KSU Root 模式**，然后按 **启动**。首次启动较慢，系统在优化应用。
5. ⋮ 菜单有音量、电源键、日志；⚙️ 是 APP 设置和语言。

## 📋 要求

- 宿主：Android 8.0+、64 位 ARM 手机（arm64-v8a）
- 每个固件约 1–3 GB 空闲空间
- 推荐较新的 Snapdragon / Dimensity / Tensor

## ⚙️ 原理

Android 5.0–17 的 arm64 程序在手机核心上原生运行，每个 Android 版本一个 engine kernel 拦截系统调用：binder 守护进程替代内核驱动，GL bridge 把 OpenGL ES 转发到手机 GPU，guest 侧小库（audio HAL、LD_PRELOAD shim 等）适配厂商代码。2.3–4.4 的 32 位程序走 patched user-mode QEMU。导入器解析固件、读 boot image 里的 init 脚本，生成服务启动计划。KSU 模式在 engine 的 exec 路径上识别 `su`/`ksud` 并提升 guest uid。

## 🛠️ 从源码构建

需要 JDK 17、Android SDK 36、NDK r28。CI（`.github/workflows/build.yml`）会重编全部 guest64 engine 并打包签名 APK，推送 `v*` tag 自动发 Release。

```bash
git clone https://github.com/plank-bbbl/AEmulator.git
cd AEmulator
export ANDROID_NDK_HOME=/path/to/ndk/28.x
for tag in 21 22 23 24 25 26 27 28 29 30 31 33 34 35 36 37; do
  sh native/guest64/build.sh $tag
done
./gradlew :app:assembleStandardRelease
```

Release 签名读根目录 `keystore.properties`（不进 git）；没有它时 release 包未签名，本地测试可用 `assembleStandardDebug`。

## 🙏 致谢

- [uxazu/AEmulator](https://github.com/uxazu/aemulator) — 上游项目，本 fork 的全部引擎与界面基础
- 原作者（[t.me/istratii_tech1](https://t.me/istratii_tech1)）的 HTC Desire HD / One M7 模拟器 — 引擎源头
- [KernelSU](https://github.com/tiann/KernelSU) — KSU Root 模式的布局与命令习惯参考（本项目不含 KernelSU 内核代码）

## 📄 许可证

GPL-3.0，见 [LICENSE](LICENSE)。Android 及各固件商标归其所有者。
