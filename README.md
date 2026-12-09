# HyperVolumeDeck

[English](README_EN.md)

为小米澎湃 OS 音量面板添加耳机模式切换和分应用音量入口的 LSPosed 模块。

原项目近期似乎已停止维护，因此由 lmk26 从 [zhhhyyyyyy 的原版 HyperVolumeANC](https://github.com/zhhhyyyyyy/HyperVolumeANC) 建立独立维护的分支，继续适配和维护。

## 应用截图

<img src="docs/screenshots/app-panel.png" alt="模块状态、面板组件和音量面板设置" width="250"> <img src="docs/screenshots/app-settings.png" alt="音量面板、模块与应用设置" width="250">

截图来自改名前的开发构建。

## 功能

- 在系统音量面板切换降噪、通透和关闭，可选超级岛通知。
- 有应用播放声音时，可进入系统的分应用音量面板。首页可单独关闭分应用音量和耳机模式入口。
- 长按组件或拖动左侧手柄可排序。可调整面板垂直位置和自动收起时间，也可分别重置为系统默认。
- 首页提供模块诊断、作用域重启、语言、主题和更新检查。

## 测试环境

- 模块：1.0.0 发布前开发构建
- 设备：小米 14（`23127PN0CC`，`houji`）
- Android：`17`
- 澎湃 OS：`OS4.0.2.0.XNCCNXM`
- SystemUI 插件：`18.3.2.76.0`
- 音质音效：`16-4.0-4-20261013`（`261013`）

## 安装

1. 从 [当前项目 Releases](https://github.com/lmk26/HyperVolumeDeck/releases) 获取 APK。
2. 在支持 libxposed API 102 的 [LSPosed](https://github.com/LSPosed/LSPosed) 中启用模块，勾选系统界面（`com.android.systemui`）、蓝牙扩展（`com.xiaomi.bluetooth`）和音质音效（`com.miui.misound`）。音质音效提供分应用音量面板。
3. 用应用右上角的入口重启作用域（需 Root），随后可在首页查看连接状态。

从原项目或改名前的开发版切换时，请先在 LSPosed 停用旧模块，避免同时修改音量面板。新包会作为独立应用安装，需要重新启用模块和配置作用域。日常修改排序和开关无需重启作用域。

## 耳机兼容

| 耳机 | 接入方式 |
| --- | --- |
| Xiaomi（含 Redmi）、Apple | 澎湃 OS 耳机服务 |
| Sony | [SonyPods](https://github.com/Mercury000/SonyPods) |
| Huawei | [HuaweiPods](https://github.com/Nshpiter/HuaweiPods) |
| OPPO | [OppoPods 上游](https://github.com/Leaf-lsgtky/OppoPods)或 [1812z 分支](https://github.com/1812z/OppoPods)，任选其一 |

## 致谢

- 感谢原作者 zhhhyyyyyy 提供耳机控制和系统音量面板实现。[原项目 HyperVolumeANC](https://github.com/zhhhyyyyyy/HyperVolumeANC)
- 感谢 [libxposed API](https://github.com/libxposed/api)（`102.0.0`，仅编译时依赖）和 [LSPosed](https://github.com/LSPosed/LSPosed)（运行框架）的开发者。
- 感谢 SonyPods、HuaweiPods、OppoPods 及其 1812z 分支的开发者提供耳机兼容接口，项目链接见上表。

本项目按 [Apache-2.0](LICENSE) 许可发布，归属声明见 [NOTICE](NOTICE)。

## 免责声明

本模块通过 Xposed API 修改系统界面和蓝牙相关行为，目前在小米澎湃 OS 4 上适配和测试。系统更新或其他模块冲突可能导致界面异常或功能失效。模块按现状提供，使用风险及相关损失由使用者承担，具体以许可证和适用法律为准。

本项目为独立维护的分支，与小米、Apple、Sony、Huawei、OPPO 及其关联公司无关联。
