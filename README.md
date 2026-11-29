# FSAuth

> **For Simple Auth** — 开源、纯本地存储、零网络权限的 Android 一体化凭证管理器。

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](./LICENSE)
[![Platform: Android](https://img.shields.io/badge/Android-9.0%2B%20(API%2028%2B)-green.svg)](./app/build.gradle.kts)
[![Stack: Kotlin + Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose%20M3-7F52FF.svg)](./app/build.gradle.kts)

**FSAuth** 将传统账号密码、两步验证器（TOTP）与安全笔记整合在一个克制、轻量的 Android 应用中。软件严格不申请 `INTERNET` 网络权限，所有数据均在设备本地加密保存，不依赖任何云端服务器或 Google Play 服务（GMS）。

---

## 核心特性

- **一体化凭证管理**：统一管理账号密码、独立或绑定的 2FA 动态验证码（RFC 6238）及加密安全笔记，并提前预留 Passkey 数据结构。
- **高效检索与快捷操作**：支持星标置顶、标签筛选、中文全拼及首字母模糊搜索；列表支持一键复制密码，验证器聚合页提供大字号 `3+3` 动态码与下周期提示。
- **内置密码生成器**：支持强随机字符（默认排除易混淆字符 `0/O`、`1/l/I`）与易读词组（Passphrase）双模式，配合等宽字符分色显示。
- **本地加密与防呆保护**：采用 Argon2id + AES-256-GCM 双层密钥体系与 SQLCipher 全库加密；内置 30 天回收站、历史密码归档、自动锁定、防截屏（`FLAG_SECURE`）与剪贴板定时清空。
- **数据自主与主流迁移**：支持一键导出自包含 `.fsauth` 加密备份，兼容从 Chrome/Edge、Bitwarden、1Password 与 Google Authenticator 迁移二维码导入，同时提供需二次验证主密码的 CSV/JSON 明文导出。
- **四套精选主题**：内置 **极简白**、**暖纸白**、**深空灰** 与 **纯黑（OLED）** 四套配色方案。

---

## 本地安全与隐私承诺

- **零网络权限**：[AndroidManifest.xml](./app/src/main/AndroidManifest.xml) 严禁声明 `android.permission.INTERNET`，从系统权限层面杜绝数据联网上传。
- **零追踪与零第三方统计**：不包含任何广告、遥测、崩溃上报或闭源 SDK，100% FOSS。
- **离线图标方案**：绝不联网拉取网站 Favicon，全部采用内置离线矢量/首字母图标。

---

## 仓库目录结构

```text
FSAuth/
├── app/                     # Android 原生应用模块（Kotlin + Jetpack Compose M3）
├── docs/                    # 项目文档中心（文档索引、用户协议、更新日志）
├── LICENSE                  # GNU General Public License v3.0 全文
└── README.md                # 项目主页说明
```

---

## 文档导航

| 文档 | 说明 |
| :--- | :--- |
| [docs/README.md](./docs/README.md) | 文档中心目录与阅读导航 |
| [docs/USER_AGREEMENT.md](./docs/USER_AGREEMENT.md) | 用户协议与本地隐私声明 |
| [docs/CHANGELOG.md](./docs/CHANGELOG.md) | 版本更新日志 |

---

## 构建与运行

### 环境要求
- **Android Studio**（Ladybug 或更新版本）
- **JDK 17**（与 `app/build.gradle.kts` 编译选项对齐）
- **Android SDK 35**（`minSdk 28` / Android 9.0+）

### 获取代码与构建
```bash
git clone https://github.com/Fadreit/FSAuth.git
cd FSAuth
```
1. 使用 Android Studio 打开仓库根目录并等待 Gradle Sync 完成。
2. 选择真机或 Android 9+ 模拟器直接运行 `:app`，或执行命令行构建调试包：
   ```bash
   ./gradlew assembleDebug
   ```

---

## 开源协议

本项目基于 **[GNU General Public License v3.0 (GPLv3)](./LICENSE)** 协议开源。任何基于本项目的修改与二次分发均须遵循 GPLv3 条款并公开相应源代码。

项目主页与问题反馈：<https://github.com/Fadreit/FSAuth>
