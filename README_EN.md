# HyperVolumeDeck

[简体中文](README.md)

An LSPosed module that adds headset listening modes and per-app volume controls to the Xiaomi HyperOS volume panel.

Upstream maintenance appears to have paused, so lmk26 created an independently maintained fork of [HyperVolumeANC by zhhhyyyyyy](https://github.com/zhhhyyyyyy/HyperVolumeANC) to continue development and compatibility updates.

## Screenshots

<img src="docs/screenshots/app-panel.png" alt="Module status, panel components and volume panel settings" width="250"> <img src="docs/screenshots/app-settings.png" alt="Volume panel, module and app settings" width="250">

The screenshots show a development build from before the rename.

## Features

- Switch between noise cancellation, transparency and Off from the system volume panel, with optional island notifications.
- Open the system per-app volume panel while an app is playing audio. The per-app volume entry and headset controls have separate toggles.
- Reorder components with a long press or the drag handle. Set or independently reset the panel position and auto-dismiss delay.
- Access module diagnostics, scope restarts, language, theme and update checks from the home screen.

## Test environment

- Module: pre-1.0.0 development build
- Device: Xiaomi 14 (`23127PN0CC`, `houji`)
- Android: `17`
- HyperOS: `OS4.0.2.0.XNCCNXM`
- SystemUI Plugin: `18.3.2.76.0`
- MiSound: `16-4.0-4-20261013` (`261013`)

## Installation

1. Get the APK from the [current project’s Releases](https://github.com/lmk26/HyperVolumeDeck/releases).
2. Enable the module in [LSPosed](https://github.com/LSPosed/LSPosed) with libxposed API 102 support. Select System UI (`com.android.systemui`), Bluetooth Extension (`com.xiaomi.bluetooth`) and MiSound (`com.miui.misound`). MiSound provides the per-app volume panel.
3. Restart the scopes using the top-right action in the app (root required). Check their connection status on the home screen.

When switching from the upstream module or an earlier development build, disable the previous module in LSPosed so that only one version modifies the volume panel. The new package installs as a separate app. Enable it in LSPosed and select its scopes again. Component order and toggles take effect without a scope restart.

## Headset compatibility

| Headsets | Integration |
| --- | --- |
| Xiaomi (including Redmi), Apple | HyperOS headset service |
| Sony | [SonyPods](https://github.com/Mercury000/SonyPods) |
| Huawei | [HuaweiPods](https://github.com/Nshpiter/HuaweiPods) |
| OPPO | Either [upstream OppoPods](https://github.com/Leaf-lsgtky/OppoPods) or the [1812z fork](https://github.com/1812z/OppoPods) |

## Credits

- Thanks to zhhhyyyyyy for the original headset controls and volume panel integration. [Original HyperVolumeANC project](https://github.com/zhhhyyyyyy/HyperVolumeANC)
- Thanks to the developers of [libxposed API](https://github.com/libxposed/api) (`102.0.0`, compile-time only) and [LSPosed](https://github.com/LSPosed/LSPosed) (runtime framework).
- Thanks to the developers of SonyPods, HuaweiPods, OppoPods and the 1812z fork for the headset compatibility interfaces linked above.

This project is licensed under [Apache-2.0](LICENSE). See [NOTICE](NOTICE) for attribution notices.

## Disclaimer

This module modifies System UI and Bluetooth behavior through the Xposed API. It has been adapted and tested on Xiaomi HyperOS 4. System updates or conflicts with other modules may cause features or the interface to malfunction. The module is provided as is and used at your own risk, subject to the license and applicable law.

This independently maintained fork is unaffiliated with Xiaomi, Apple, Sony, Huawei, OPPO or their affiliates.
