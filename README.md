# Magpie Lite

一个原生 Android 的本地 OpenAI 兼容网关，替代 proot 里较重的 Magpie 启动方式。

Magpie Lite 只监听本机 `127.0.0.1`，提供网页管理、供应商管理、模型列表、路由分组、用量统计、日志和保活能力。它不是官方 Magpie 的完整复刻；需要官方完整版时可以使用内置完整版或从官方发行页下载。

> 本项目与 Magpie 官方没有关联。完整版 APK 内置了官方 Magpie 的 Android arm64 二进制；官方 Magpie 使用 MIT 许可证，详见 [NOTICE.md](NOTICE.md) 和 [LICENSE-Magpie](LICENSE-Magpie)。

## 下载

成品在 [Releases](https://github.com/LvShu2009/MagpieLite/releases/latest)（手机上也同步放在 `/storage/emulated/0/LvShu/apks/`）：

| 文件 | 大小 | 说明 |
|---|---|---|
| `MagpieLite.apk` | 约 51 MB | 完整版：内置官方 Magpie 0.1.7433，免 Root 启动官方完整版 |
| `MagpieLite-slim.apk` | 约 221 KB | 轻量版：不内置官方二进制，完整版下载入口跳转浏览器 |

直接下载：

- 完整版：`https://github.com/LvShu2009/MagpieLite/releases/latest/download/MagpieLite.apk`
- 轻量版：`https://github.com/LvShu2009/MagpieLite/releases/latest/download/MagpieLite-slim.apk`

轻量版的“下载完整版（浏览器打开）”默认就指向上面的完整版地址；完整版 APK 也可从小飞机网盘分享页获取：`https://share.feijipan.com/s/hWhmElFp`（分享页，需转存/用 App 下载，不是 HTTP 直链）。

## 主要功能

- **本地 OpenAI 兼容网关**：`http://127.0.0.1:3498/v1`（可在设置里改端口）
- **网页管理**：`http://127.0.0.1:3498/`
  - 概览、供应商、模型、路由、用量、日志、设置、完整版
  - 供应商新增/编辑/删除/启停，获取上游模型，测试连接
  - 自定义路由分组：请求模型名使用 `group/分组ID`；`auto/模型` 自动尝试
  - 请求数、成功/失败、Token 用量统计
  - 日志查看/清理，备份导出/导入
  - 端口修改（服务自动重启并跳转）、开机自启、自动拉起、隐藏后台
- **内置供应商预设**（API Key 为空、默认停用，填自己的 Key 后即可用）：
  - DeepSeek 官方
  - 蚂蚁数科（Ant Digital / 支付宝系）
  - OpenAI 官方
  - Claude 官方（Anthropic）
  - 硅基流动
  - Google Gemini（OpenAI 兼容）
  - Grok（xAI API Key）
  - ChatGPT 订阅（Codex 后端，账号 OAuth 登录）
  - Grok 订阅（SuperGrok，设备码登录）
- **自定义请求头**：每个供应商可配置多行 `Header: value`，对所有上游请求生效
- **Response API 开关**：供应商可选 `/responses`；网关会把 `/v1/chat/completions` 翻译成 Responses 请求，支持流式、工具调用和用量
- **账号订阅（实验性）**：ChatGPT（Codex OAuth + PKCE）与 Grok（xAI 设备码 OAuth），自动刷新令牌、自动拉取模型；属于第三方私有接口，可能随时失效
- **完整版下载源选择**：完整版 APK 可走 GitHub 或网盘直链；轻量版下载官方 Magpie 二进制时也可在设置里选 GitHub 或网盘直链
- **官方完整版**
  - 完整版 APK 内置官方 Magpie Android arm64 二进制，免 Root 启动
  - 官方网关 `http://127.0.0.1:3599/v1`，官方网页 `http://127.0.0.1:3431/?k=...`
  - 轻量版不内置二进制；可在网页/App 设置里选择 GitHub 或网盘直链，再下载官方二进制或完整版 APK
- **Root / Shizuku 更新（实验性）**
  - 完整版/轻量版网页“完整版”页提供“更新官方最新版（Root / Shizuku）”
  - 会动态查询官方最新 release、下载到 App 私有目录、SHA-256 校验，再通过 Root 或 Shizuku(rish) 启动
  - 当前这台手机镜像下载不稳定，完整更新流程未完全跑通；Shizuku 路径需要 rish，本机未实测
- **一键复制**：完整版 API `http://127.0.0.1:3599/v1`、Lite API、管理页地址等

## 快速使用

1. 安装 `MagpieLite.apk`（完整版）或 `MagpieLite-slim.apk`（轻量版）。
2. 打开 App，点击“启动”。
3. 浏览器打开 `http://127.0.0.1:3498/`。
4. 在“供应商”页点对应预设卡片的“编辑”，填入自己的 API Key（输入后会自动勾选启用），保存。
5. 点“复制 API”，把 `http://127.0.0.1:3498/v1` 填到 DSH 的供应商 API 地址；API Key 可填任意值或留空（Lite 当前不校验）。
6. 需要官方完整版时：
   - 完整版：完整版页“官方完整版”点“启动”，或复制 `http://127.0.0.1:3599/v1` 作为 API 地址；
   - 轻量版：点“下载完整版（浏览器打开）”下载完整版 APK，或准备 Root/Shizuku 更新。

## 构建

依赖：

- Android SDK Platform 34 / Build-Tools 34.0.0
- `aapt`、`javac`、`d8`、`zipalign`、`apksigner`
- JDK 17+（须先运行 `scripts/strip_methodparams.py` 再执行 D8）
- Python 3

获取官方二进制并构建完整版：

```bash
./scripts/fetch-official.sh             # 下载官方 Android arm64 到 lib/arm64-v8a/libmagpie.so
export ANDROID_JAR=/path/to/android.jar
export D8_JAR=/path/to/d8.jar
export MAGPIE_KEYSTORE=/path/to/your.keystore
export MAGPIE_KS_PASS=your-store-password
export MAGPIE_KEY_PASS=your-key-password
./scripts/build.sh full                 # 输出 dist/MagpieLite.apk
./scripts/build.sh slim                 # 输出 dist/MagpieLite-slim.apk
```

仓库**不包含**签名 keystore、API Key 或用户私人配置。`scripts/fetch-official.sh` 默认固定下载官方 0.1.7433 的 Android arm64，并校验 SHA-256；如官方更新，请同时修改脚本里的版本/SHA 和 `OfficialMagpie.java` 里的 `VERSION` 常量。

如需使用 GitHub Releases 发布，直接把 `dist/` 下两个 APK 作为 release assets 即可。

## 相关插件

- [`dsh-magpie-forward`](https://github.com/LvShu2009/dsh-magpie-forward)：给 DSH 用的固定入口
  `127.0.0.1:3425` 转发到你自己的 Magpie 网关，带看门狗自动重启。
- 已提交到 [awesome-dsh-mobile-plugins#29](https://github.com/WSK-build/awesome-dsh-mobile-plugins/pull/29)。

## 已知限制

- 官方完整版启动需要 Android arm64；完整版 APK 已内置二进制，不依赖下载。
- Android 10+ 不允许直接执行 App 私有目录里下载的二进制（W^X），所以轻量版需要 Root 或 Shizuku(rish) 才能启动下载的官方二进制；完整版不受此限制。
- Shizuku 更新路径需要 `rish`；本机没有 Shizuku/rish，未实测。
- 当前完整版官方版本固定为 `0.1.7433`；更新需重新打包或通过 Root/Shizuku 更新按钮。
- “隐藏后台”开启后，离开 App 会把任务从最近任务移除；服务继续运行。可从桌面或通知重新打开。
- 本项目仅绑定 `127.0.0.1`，未提供局域网/公网访问与鉴权。

## License

本项目代码使用 MIT License（见 `LICENSE`）。内置的官方 Magpie 二进制使用官方 MIT License（见 `LICENSE-Magpie`）。
