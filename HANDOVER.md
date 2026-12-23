# Magpie Lite 交接文档

更新时间：2026-12-23

## 1. 一句话

原生 Android 本地 OpenAI 兼容网关（不依赖 proot/Node/Go），外加一个可选的“官方完整版 Magpie”入口。当前最新 App 为 **v1.12.16**，内置官方 Magpie **0.1.7217**。

## 2. 仓库与发布

| 项目 | 地址 | 状态 |
|---|---|---|
| 主 App | https://github.com/LvShu2009/MagpieLite | 最新 Release **v1.12.16** |
| DSH 转发插件 | https://github.com/LvShu2009/dsh-magpie-forward | 1.0.0，PR 已合并 |
| 插件清单 PR | https://github.com/WSK-build/awesome-dsh-mobile-plugins/pull/29 | 已 merged |
| 轻量版完整版下载 | `https://github.com/LvShu2009/MagpieLite/releases/latest/download/MagpieLite.apk` | 默认内置在轻量版 |

本地仓库：

- 主 App：`/root/work/MagpieLite`
- 插件：`/root/work/dsh-magpie-forward`
- 旧工作副本：`/root/work/magpie-lite`
- 签名 keystore：`/root/work/magpie-lite/magpie-lite.keystore`（**不要提交/不要外传**）
- 手机成品：`/storage/emulated/0/LvShu/apks/MagpieLite.apk`、`MagpieLite-slim.apk`

**重要：GitHub token、API key、keystore 密码都没有写进仓库和 APK；不要把它们写进交接文档或提交记录。**

## 3. 当前运行的组件

| 组件 | 地址 | 当前版本 |
|---|---|---|
| Magpie Lite 网关 | `127.0.0.1:3498/v1` | App v1.12.16 |
| Magpie Lite 网页 | `127.0.0.1:3498/` | 同上 |
| 内置官方完整版网页 | `127.0.0.1:3431/` | 0.1.7217 |
| 内置官方完整版网关 | `127.0.0.1:3599/v1` | 0.1.7217 |
| 插件版官方 Magpie 网页 | `127.0.0.1:3430/` | 0.1.7217 |
| 插件版官方 Magpie 网关 | `127.0.0.1:3499/v1` | 0.1.7217 |
| DSH 转发插件 | `127.0.0.1:3425/v1` | 转发到 3499 |

插件版官方二进制：`/root/work/magpie-cli/magpie.bin`，由 `/root/work/magpie-watchdog.mjs` 保活；网页自带在线更新按钮，已实际跑通 0.1.7210 → 0.1.7217。

## 4. 主要功能

- 网页管理：概览、供应商、模型、路由、用量、日志、设置、完整版
- 供应商增删改查/启停、获取上游模型、测试连接
- 内置预设（API Key 为空、默认停用）：DeepSeek 官方、蚂蚁数科（支付宝系）、OpenAI 官方、Claude 官方、硅基流动
- 路由组：请求名 `group/分组ID`；`auto/模型` 自动尝试
- 请求数/成功失败/Token 用量、日志、备份导入导出
- 端口修改、开机自启、自动拉起、隐藏后台
- 完整版：内置官方 Android arm64 二进制作为 native 库，免 Root 启动；轻量版通过浏览器链接下载完整版 APK
- 液态玻璃 UI：GlassCard / GlassButton / GlassEditText / GlassDialog；自定义背景图

## 5. 近期 UI 改动（重点）

- **沉浸式状态栏/导航栏**：`Ui.applyImmersive()`，系统栏透明、背景图延伸到状态栏下、内容用 WindowInsets 让出安全区
- **模糊强度 0**：`BackgroundManager.reload()` 在 blur=0 时直接使用原图采样，不再用 320px 缩略图，避免“拉到 0 还是糊”
- **玻璃透明度语义修正**：以前实际控制“白色蒙版浓度”，现在改为真正的透明度；数值越高越透明；旧设置自动迁移（旧 0 → 新 100）
- **折射强度**：新增滑杆；实现为只在边缘环形区域做轻微背景放大，中心 1:1 对齐；0 = 关闭
  - v1.12.14 修复玻璃内外亮度不一致：玻璃内部同步叠加主界面的 `0x14000000` 压暗层，避免看起来像折射/错位
  - v1.12.15 修复折射为 0 时函数提前 return、压暗层漏画的问题
  - **v1.12.16 修复滚动后卡片背景错位（真正原因）**：`Ui.drawGlassCrop()` 在卡片部分滚出屏幕时，源矩形被裁到图片边界，但目标矩形没跟着裁，导致整张背景被压缩进卡片；看起来像卡片里还有折射/重影。现改为源矩形与目标矩形同步裁剪，滚动后卡片内外背景对齐
  - 排查结论：`drawGlassBackground` 日志确认 `ref=0`，折射环确实没画；问题来自上面这个源/目标裁剪不一致
- **弹窗**：供应商编辑/删除确认都改成 GlassCard + GlassButton；弹窗内玻璃改用屏幕坐标采样
- **隐藏后台**：标签写“不在最近任务显示”；通过 `onUserLeaveHint` + `finishAndRemoveTask()` 实现，服务继续运行

## 6. 构建

主仓库已带脚本：

```bash
cd /root/work/MagpieLite
export ANDROID_JAR=/root/android-sdk/platforms/android-34/android.jar
export D8_JAR=/root/android-sdk/build-tools/34.0.0/lib/d8.jar
export MAGPIE_KEYSTORE=/root/work/magpie-lite/magpie-lite.keystore
export MAGPIE_KS_PASS=...        # 私有，不要写入仓库
export MAGPIE_KEY_PASS=...
./scripts/build.sh full          # 输出 dist/MagpieLite.apk（约 47MB）
./scripts/build.sh slim          # 输出 dist/MagpieLite-slim.apk（约 225KB）
```

- 完整版需要 `lib/arm64-v8a/libmagpie.so`；可用 `scripts/fetch-official.sh` 下载（当前固定 0.1.7217 + SHA-256）
- 签名固定使用 `--v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true`
- 构建中间产物已清理；源码、`lib/`、keystore 等保留

## 7. 已知问题 / 待办

1. **Shizuku 更新路径未实测**：本机没有 Shizuku/rish；代码已支持 rish 把下载的二进制放到 `/data/local/tmp` 再启动。Root 更新也实现了，但镜像下载不稳定，完整跑通需要网络好。
2. **内置官方二进制更新**：当前固定 `0.1.7217`；官方再更新时需要重新下载 Android arm64、改 `OfficialMagpie.VERSION`/SHA、重打 APK。
3. **包名**：目前仍是 `com.magpie.lite`（历史包名）；如果要求包名含 `lvshu`，需要做安装迁移方案，直接改名会导致旧数据不可用。
4. **隐藏后台**：开启后离开 App 会把最近任务移除，服务继续；再次打开可从桌面或通知进入。
5. **GitHub push**：本机 `git push` 偶发 TLS 错误；必要时可用 GitHub Contents API 更新单文件或重试。复制 remote 时不要把 token 留在 `.git/config`。
6. **折射/滚动错位**：v1.12.16 已修复并用虚拟屏截图验证（滚动后卡片内外背景连续；修复前卡片里会出现重复/错位的脸）。白色卡片边框仍在，那是玻璃边框不是折射；若 100% 透明时连边框也要消失，可再把边框透明度跟随透明度参数。

## 8. 上下文压缩摘要

- 项目：原生 Android Magpie Lite + DSH 转发插件 + Glass UI 工具包。
- 当前 App：v1.12.16；内置官方 Magpie 0.1.7217；Release 已上传两个 APK。
- 当前插件：dsh-magpie-forward 1.0.0，已收录进 awesome-dsh-mobile-plugins。
- 端口：Lite 3498；内置官方 3431/3599；插件版官方 3430/3499；转发器 3425。
- 安全：仓库/APK 不含个人 API key、GitHub token、keystore 密码；预设供应商 key 为空。
- 当前已修复的问题：滚动后卡片里背景错位/重影（看起来像折射）；根因是卡片部分滚出屏幕时 `drawGlassCrop` 源矩形被裁而目标矩形没裁，v1.12.16 已修复并虚拟屏验证。
- 用户偏好：安卓 UI 要统一风格（蓝色主色、玻璃效果要贯穿控件和弹窗、模糊/透明度/折射参数要一致生效）；APK 包名要求含 lvshu（当前历史包名例外）；签名要求 V1+V2+V3；开发要有日志、本地 git 仓库，打完包再单独打包源码并带交接文档。
