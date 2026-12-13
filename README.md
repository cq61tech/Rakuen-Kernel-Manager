<p align="center">
  <img src="https://cq61tech.github.io/rakuen-9810-kernel/assets/img/applogo.png" alt="Rakuen Kernel Manager" width="112" />
</p>

<h1 align="center">Rakuen Kernel Manager (RKM)</h1>

<p align="center">
  Companion Jetpack Compose manager built specifically for <strong>Rakuen9810Kernel</strong> on Exynos 9810 (Galaxy S9, S9+, Note 9).
</p>

<p align="center">
  <a href="https://github.com/cq61tech/Rakuen-Kernel-Manager/releases/latest">
    <img src="https://img.shields.io/github/v/release/cq61tech/Rakuen-Kernel-Manager?style=flat-square&color=7C4DFF" alt="Latest Release" />
  </a>
  <img src="https://img.shields.io/badge/Platform-Exynos%209810-212121?style=flat-square" alt="Exynos 9810" />
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20%2B%20M3-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
</p>

<p align="center">
  <a href="https://cq61tech.github.io/rakuen-9810-kernel/"><strong>Website</strong></a> ·
  <a href="https://github.com/cq61tech/Rakuen-Kernel-Manager/releases/latest"><strong>Download APK</strong></a> ·
  <a href="https://github.com/cq61tech/rakuen-9810-kernel"><strong>Rakuen9810Kernel</strong></a>
</p>

---

## Screenshots

<p align="center">
  <img src="https://cq61tech.github.io/rakuen-9810-kernel/assets/img/rkm_home.png" alt="RKM Dashboard" width="260" />
  &nbsp;&nbsp;
  <img src="https://cq61tech.github.io/rakuen-9810-kernel/assets/img/rkm_gpu.png" alt="RKM GPU 598 MHz Tuning" width="260" />
</p>

## Features

- **SuSFS-Proof Kernel Verification:** Reads the real `CONFIG_LOCALVERSION` directly from `/proc/config.gz`, so kernel detection and telemetry stay accurate even while SuSFS spoofs `uname` globally.
- **Boot Handshake Pair:** Pairs with Rakuen9810Kernel `v1.2+` (`service.d` handshake) on BakaSU and SuSFS builds to unlock full clocks and tweaks automatically at boot.
- **Live Telemetry & Quick Profiles:** Real-time big/LITTLE CPU clocks, GPU frequency, thermals, RAM bar, and one-tap **Balanced**, **Performance**, and **Battery** profiles.
- **CPU & Hotplug Controls:** Manage big (`2.89 GHz`) and LITTLE (`1.95 GHz`) clusters, `exynos-hotplug_governor` max online cores, and `schedutil` `up_rate_limit_us` (`1000 us`).
- **Mali-G72 MP18 GPU Unlock:** Clear `dvfs_max_lock` in one toggle to bypass ROM `powerhint.json` `572 MHz` caps and actually use the **598 MHz** OC step, plus `highspeed_load` and `polling_speed` DVFS sliders.
- **I/O, VM & Apply on Boot:** Switch storage I/O schedulers (`deadline`, etc.), tune `swappiness`, `vfs_cache_pressure`, and `watermark_scale_factor`, and restore settings automatically after reboot.
- **Material You 3 UI:** Dynamic Monet colors on Android 12+, pure black AMOLED mode, configurable floating pill dock (size, opacity, offset, hide-on-scroll, icon-only), spring transitions, predictive back, and **EN / TR / RU** localization.

## Requirements

- **Device:** Samsung Galaxy S9 (`starlte`), Galaxy S9+ (`star2lte`), or Galaxy Note 9 (`crownlte`) - Exynos 9810 only.
- **Kernel:** [Rakuen9810Kernel v1.2+](https://github.com/cq61tech/rakuen-9810-kernel/releases)
- **Android:** Android 8.0+ (Android 12+ for Monet dynamic colors)
- **Root:** Root access via `libsu`. Tested with [BakaSU v4.2.0-rc3](https://github.com/Baka-SU/BakaSU/releases/tag/v4.2.0-rc3) and [BRENE SuSFS](https://github.com/rrr333nnn333/BRENE/releases) (original SuSFS did not work properly during testing; BRENE works 100%).

## Installation

1. Download the latest `RakuenKernelManager-v*.apk` from [Releases](https://github.com/cq61tech/Rakuen-Kernel-Manager/releases/latest).
2. Install the APK and grant root permission on first launch.
3. *(Upgrading from `v0.0.4` or older test builds)* Uninstall the old debug-signed build once before installing `v0.0.5+`, as newer releases use a permanent release keystore.

## Building from Source

RKM builds cleanly with JDK 17 and Gradle 8.9 (or automatically via `.github/workflows/build-apk.yml`):

```bash
gradle assembleRelease --no-daemon
```

To sign with your own release keystore, export `RKM_KEYSTORE_PATH`, `RKM_KEYSTORE_PASSWORD`, `RKM_KEY_ALIAS`, and `RKM_KEY_PASSWORD` before running Gradle (falls back to debug signing when unset).

## Related Links

- **Official Website & Changelogs:** https://cq61tech.github.io/rakuen-9810-kernel/
- **Kernel Source (GPLv2):** https://github.com/cq61tech/rakuen-9810-kernel
