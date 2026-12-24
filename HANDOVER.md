# Magpie Lite 交接文档

更新时间：2026-12-23

## 1. 一句话

原生 Android 本地 OpenAI 兼容网关（不依赖 proot/Node/Go），外加一个可选的“官方完整版 Magpie”入口。当前最新 App 为 **v1.13.3**（轻量版与完整版均已构建，完整版已安装），官方 Magpie 已更新到 **0.1.7433**。

## 2. 仓库与发布

| 项目 | 地址 | 状态 |
|---|---|---|
| 主 App | https://github.com/LvShu2009/MagpieLite | 最新 Release **v1.13.3** |
| DSH 转发插件 | https://github.com/LvShu2009/dsh-magpie-forward | 1.3.0（自动导入 + 模型页一键导入面板，走 DSH Remote），PR 已合并 |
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
| Magpie Lite 网关 | `127.0.0.1:3498/v1` | App v1.13.3（完整版已安装） |
| Magpie Lite 网页 | `127.0.0.1:3498/` | 同上 |
| 内置官方完整版网页 | `127.0.0.1:3431/` | 0.1.7433（当前停止；用户不用内置完整版） |
| 内置官方完整版网关 | `127.0.0.1:3599/v1` | 0.1.7433（当前停止） |
| 插件版官方 Magpie 网页 | `127.0.0.1:3430/` | 0.1.7433（运行中） |
| 插件版官方 Magpie 网关 | `127.0.0.1:3499/v1` | 0.1.7433（运行中，19 个模型） |
| DSH 转发插件 | `127.0.0.1:3425/v1` | 转发到 3499 |

插件版官方二进制：`/root/work/magpie-cli/magpie.bin`，由 `/root/work/magpie-watchdog.mjs` 保活；网页自带在线更新按钮，已实际跑通 0.1.7210 → 0.1.7433。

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

## 5.1 v1.13.3 新功能（轻量版与完整版均已实现）

- **自定义请求头**：供应商编辑页新增「自定义 Headers（每行一个，如 X-Foo: bar）」，请求、拉取模型、测试连接都会带上；网页端同样可编辑
- **Response API**：供应商编辑页新增开关；开启后网关把 `/v1/chat/completions` 翻译成上游 `/responses`，支持流式、工具调用、usage；网页端也要能编辑
- **ChatGPT 订阅 / Grok 订阅**（实验性）：
  - 添加供应商时类型选「ChatGPT 订阅」或「Grok 订阅」，点登录：ChatGPT 走 Codex OAuth + PKCE（本机 1455 回调），Grok 走 xAI 设备码
  - 登录后自动拉取模型、保存令牌并自动刷新；走 Responses API；协议参照 RikkaHub
  - 令牌存在 App 私有 providers JSON 里，不进仓库/APK
  - 需要真实账号才能完整验证，目前只验证了配置/编译/模拟 Responses 转换
- **完整版下载源选择**：设置里可填「完整版 APK 网盘直链」；官方 Magpie 二进制下载源可选 GitHub 或网盘直链；网页端与 App 端都生效
- **预设**：新增 Google Gemini（OpenAI 兼容）、Grok（API Key）、ChatGPT 订阅、Grok 订阅
- **回归验证**：用 mock Responses 服务验证了非流式、SSE 流式、工具调用、自定义 Header 和 API Key 转发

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

- 完整版需要 `lib/arm64-v8a/libmagpie.so`；可用 `scripts/fetch-official.sh` 下载（当前固定 0.1.7433 + SHA-256）
- 签名固定使用 `--v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true`
- 构建中间产物已清理；源码、`lib/`、keystore 等保留

## 5.2 地址说明（2026-12-24 用户截图核对）

- `3498`：轻量版 App 自己的 Lite 网关/网页；当前 9 个供应商预设全部停用，所以页面显示模型数 0。启用/登录一个供应商后才有模型。
- `3499` / `3430`：插件版官方 Magpie（`/root/work/magpie-cli/magpie.bin`，看门狗保活）；DSH 的 `magpie` 路由和 `3425` 转发都指向它，当前 19 个模型。
- `3599` / `3431`：内置官方完整版（完整版 APK 内置 0.1.7433，免 Root）；**当前停止**（用户不用内置完整版）；需要时在 App 里点「官方完整版（下载/启动）」启动。它的供应商配置为空，启动后 0 个模型；需要去 `3431` 网页里加供应商，或在轻量版里启用供应商后重启/同步配置。
- `3599` 是 API base URL，不是网页；浏览器直接打开会失败/看不到界面。网页应开 `3431`（内置完整版）、`3430`（插件版官方）或 `3498`（轻量版）。
- 用户截图里点「复制完整版 API（3599）」后用浏览器打开报 `ERR_CONNECTION_REFUSED`，原因是当时装的是轻量版（未内置完整版，3599 没启动）；现在完整版已安装并启动，3599/3431 正常。

## 5.3 v1.13.3（2026-12-24 官方更新）

- 官方 Magpie 从 0.1.7345 更新到 **0.1.7433**（SHA 6fb2c67352294d8694270201f4db5c8f4151149085741668d95edbd19be9af82）
- 插件版官方（3499/3430）已重启到 0.1.7433，仍 19 个模型
- 完整版 APK 重新打包，内置 0.1.7433；轻量版同步更新固定版本/SHA
- 修复 `OfficialMagpie.execRoot()`：应用进程 PATH 里没有 `su` 时，自动尝试 `/system/bin/su`、`/system/xbin/su`、`/data/adb/ksu/bin/su`，解决 Root 启动/更新报 `Cannot run program "su"` 的问题
- 当前用户不用内置完整版，3431/3599 保持停止；DSH 继续用插件版 3499/3425

## 5.4 完整版网盘入口（2026-12-24）

- 用户已上传完整版 **v1.13.3** 到小飞机网盘，分享页：`https://share.feijipan.com/s/hWhmElFp`
- 分享页里文件：`MagpieLite.apk`，50.22MB，今天 21:40，永久有效
- 这是**小飞机网盘分享页**，不是 HTTP 文件直链；轻量版的「网盘」入口会打开该分享页（需要转存/用 App 下载）；「GitHub」入口仍是直接 APK
- 轻量版 **v1.13.3** 已把该分享页写进 `Prefs.DEFAULT_OFFICIAL_APK_NETDISK_URL`，作为「完整版 APK 网盘直链」默认值；用户仍可在设置里改/清空
- 官方 Magpie 二进制网盘直链仍为空（用户只传了完整版 APK）；二进制下载源默认 GitHub
- 完整版 v1.13.3（内置 0.1.7433）保持不变；轻量版 v1.13.3 已重打并替换 GitHub release 的 slim 资产

## 6.1 DSH 插件版 Magpie 自动导入修复（2026-12-24）

问题：之前把 `magpie-provider` 写进插件包 `cordis.patch.yml`，只带一个 `auto` 模型；供应商 row 会覆盖 `llm-pi-ai` 字典里的 `magpie` 路由，导致模型列表被替换、API Key 引用丢失。随后手动加的 row 又没有 `apiKeyEnv`，pi-ai 报 `No API key for provider: magpie`。

修复：
- 插件包不再硬编码 provider row，只在运行时发现设置里没有 `magpie` 路由时，读取网关 `/v1/models` 并通过 `configEditor.insert` 写入 `magpie-provider`（apiKeyEnv=`MAGPIE_GATEWAY_KEY`，不存在时写占位值 `magpie-local`）
- 当前 profile 已删除手动 row，恢复原来的 `magpie` 路由（baseURL 3499，apiKeyEnv 保留），默认模型恢复为 `magpie/antdigital/deepseek-v4.1-flash-1017`
- dsh-magpie-forward 升到 1.2.0 并推送到 GitHub

## 6.2 插件 v1.3.0：模型页一键导入面板（2026-12-24）

想法：装插件后自动把 Magpie 加进 DSH 模型列表；其他模型可一键导入；已有插件/升级时不要重复导入。

实现：
- 自动导入：等 `configEditor` 就绪，若 `llm.listConfigurableProviders()` 里没有 `magpie`，才插入 `magpie-provider`（全部模型，含 contextWindow/maxTokens/input/reasoningEfforts）；已存在则跳过，**不覆盖用户手动配置**
- 模型页底部「本地 Magpie」面板（client 插槽 `settings.models.footer`）：
  - 面板通过 **DSH 自带 Remote 服务**（`remote.settings` / `remote.llm` / `remote.credentials`）读写，不再自己发 fetch；v1.2.0 的宿主 `/magpie-import/*` 路由已移除
  - `settings.describe()` 取当前 `magpie` 供应商（支持 dict 或 provider row）；`llm.discoverModels('llm-pi-ai', {provider:'magpie'})` 取网关模型；`settings.mutate()` 只补缺失模型
  - 已有供应商：`set` 到对应 `models` 路径，按模型 id 去重；无供应商：在 `llm-pi-ai` 的 `providers.magpie` 下创建
  - `credentials.describe/set` 确保 `MAGPIE_GATEWAY_KEY` 有 `magpie-local` 占位值
  - 面板显示「已导入 x/y」、每模型「导入/已导入」、「一键导入本地（N 个缺失）」、「刷新」
  - 使用 DSH 设置页主题变量/字体，UI 风格一致
- 版本升级不重复导入：自动导入按 `llm` 路由判断；面板按模型 id 合并；已有配置不覆盖

文件：
- 已安装本地插件：`/root/work/magpie-forward/plugin`（`@local/magpie-forward` **1.3.0**，`client.js` 走 Remote）
- 发布仓库：`/root/work/dsh-magpie-forward` **1.3.0**
- 手机插件包：`/root/work/magpie-phone-plugin/magpie-phone-plugin.zip`（含 `client.js`、官方 0.1.7433 运行时）
- 当前运行中的 DSH 仍是旧插件；需重启 DSHBox / DSH 一次加载 1.3.0，刷新 Web 页面后模型页底部出现面板

验证：
- 用 mock Remote 验证客户端：loadState 取 1/2 已导入、缺失 1；一键导入 → 写入 `providers.magpie.models` 且合并为 `[a,b]`，`inputModalities` 映射为 `input`；凭据自动补写；无重复
- 验证 auto-import 等待 `configEditor` 的重试（mock configEditor 延迟就绪，最终插入 19 个模型）
- 验证三个包的 client 模块 id 与 `settings.models.footer` 注册
- 搭建临时 `webtest` profile + mock 网关（20 个模型）验证插件 1.3.0 启动与 Remote 服务契约；浏览器工具在临时 Web 页的侧边栏点击不稳定，未完成真实面板点击的截图验证；用户重启 DSHBox 后实机看一眼
- 用临时 DSH 验证了 v1.2.0 的 fetch 面板在浏览器工具里请求长期 pending；因此改用 DSH Remote

## 6.3 App v1.13.3：供应商编辑弹窗键盘收起后压扁修复（2026-12-24）

问题：供应商编辑弹窗里点输入框，键盘弹出再收起后，整个表单被压扁（EditText 高度、字号、滚动区域都不对）。

原因：`ProvidersActivity.showEditDialog` 给 Dialog 窗口设置了 `SOFT_INPUT_ADJUST_RESIZE`；IME 弹出时窗口被缩矮，收起后 Dialog 窗口没有恢复到原来的 `WRAP_CONTENT` 高度，布局停在键盘可见时的尺寸。

修复：
- Dialog 窗口 softInputMode 改为 `SOFT_INPUT_ADJUST_PAN | SOFT_INPUT_STATE_UNSPECIFIED`
- 增加 `ViewTreeObserver.OnGlobalLayoutListener`：检测 IME 从可见变隐藏时，重新 `setLayout(MATCH_PARENT, WRAP_CONTENT)` 并 requestLayout root/panel/scroll
- 弹窗关闭时移除 listener
- 轻量版 / 完整版同一份代码，均已重打；versionCode 55 / versionName 1.13.3
- 完整版已安装到手机；完整版 APK 和 slim 都已复制到 `/storage/emulated/0/LvShu/apks/`

## 6.4 插件 v1.4.0：DSH 设置里的 Magpie 标签页 + 官方自更新（2026-12-24）

- 面板从「模型页底部」改成「设置」里独立的 **Magpie** 标签页（`settings.section`，id=magpie），不会藏在模型列表最底下
- UI 抄 Magpie Lite App：蓝色圆角玻璃卡片、蓝色主按钮、白色半透明次级按钮、浅蓝渐变页面
- Magpie 标签页包含：
  - 本地 Magpie 模型导入（Remote settings/llm/credentials，一键/单模型，按 id 去重）
  - 官方 Magpie 更新入口 → `/magpie-update/` 页面
- 更新页（宿主渲染 HTML，不依赖浏览器 fetch）：
  - 检查 `yetone/magpie-releases` 最新 Release，显示当前版本 / 官方最新版
  - 一键下载 `magpie-cli-android-arm64`，SHA256 校验，替换插件网关二进制并重启
  - 多线程 Range 下载，GitHub 直连 + gh-proxy/ghproxy.net 回退，保留 `.bak`
  - 配置 `update.binaryPath`（当前 `/root/work/magpie-cli/magpie.bin`）、`update.assetName`
  - 只更新插件网关，不改 App 内置完整版；以后官方 Magpie 更新不需要重打插件/App
- 发布版 `dsh-magpie-forward` 增加便携 `watchdog.mjs`，`cordis.patch.yml` 默认启用看门狗（管理 `/root/work/magpie-cli/magpie.bin`），更新后能自动重启网关
- 测试：
  - 官方检查：当前 0.1.7433 → 最新 **0.1.7467**，SHA `aa15b9eafba9...`
  - mock updater：check → install → 替换文件 → 0.2.0，SHA 校验通过
  - 更新页路由 GET/检查：返回页面并显示 0.1.7433 / 0.1.7467
  - 真实 0.1.7467 下载到 `/tmp/magpie-install-test/magpie.bin` 的测试因网络太慢中止（多线程分片已开始写盘；未替换正在运行的 0.1.7433 网关）；mock 安装/替换/SHA 校验通过
  - 客户端 settings.section 注册验证；三个包 id/label/更新链接正常
- 当前运行的 DSH 仍是 1.3.0 旧插件；需要重启 DSHBox/DSH 一次加载 1.4.0，设置里才会出现 Magpie 标签页

## 6.5 插件市场（awesome-dsh-mobile-plugins）说明

- 市场条目是 `WSK-build/awesome-dsh-mobile-plugins` 的 `data/plugins/LvShu2009__dsh-magpie-forward.yml`，只有 `url`、名称、分类、静态描述
- 按该仓库贡献指南，源码安装命令是 `github:LvShu2009/dsh-magpie-forward`，**跟随仓库默认分支**；安装按钮拿的是我们 main 的最新代码（1.4.0），不需要等 awesome 合并
- 卡片上那段「固定入口…带看门狗」的旧描述来自 awesome 的 YAML，需要给 WSK-build/awesome-dsh-mobile-plugins 提 PR 合并后才会变
- 本机已有 `@local/magpie-forward`（本地链接开发包）；市场装的是 `dsh-magpie-forward`（发布包），不要在同一 profile 同时装两个，否则 3425/面板会冲突

## 6.6 插件 v1.4.1：修复 Magpie 面板 discovery 报错（2026-12-25）

现象：DSH 设置里出现 Magpie 标签页，但「本地 Magpie」卡片报错：
`加载失败：pi-ai ships no catalog for provider "magpie", ... set a baseURL, or enter this provider's models by hand`。

原因：面板调用 `remote.llm.discoverModels('llm-pi-ai', { provider: 'magpie' })` 时没带 `baseURL` / `api`。pi-ai 的 discovery 对非内置供应商不会自己读配置，必须由调用方把端点 facts 放进 request；只给 provider 会走“没有内置目录”分支报这个错。

修复：
- client 读取当前 `magpie` 供应商配置，把 `baseURL`、`api` 一起传给 `discoverModels`
- 无供应商时仍用默认 `http://127.0.0.1:3425/v1` + `openai-completions`
- 面板和自动导入逻辑不变；凭据仍由 `MAGPIE_GATEWAY_KEY` 解析

验证：
- 临时 `webtest2` profile + 真实 3499 网关（19 模型）实机验证：设置 → Magpie → 本地 Magpie 显示「Magpie 供应商已存在 · 已导入 19/19 个模型」，网关地址和模型列表正常
- DSH 客户端热更新生效：改写 `client.js` 后，live 3080 的 boot manifest 里 `@local/magpie-forward` rev 自动变化并加载新代码，无需重启 DSH；用户刷新页面即可
- 更新页 live 3080 `/magpie-update/` 验证：当前 0.1.7433，官方最新 0.1.7473（页面会实时检查）
- 插件版本 1.4.1 已推送到 dsh-magpie-forward main

## 7. 已知问题 / 待办

1. **Shizuku 更新路径未实测**：本机没有 Shizuku/rish；代码已支持 rish 把下载的二进制放到 `/data/local/tmp` 再启动。Root 更新也实现了，但镜像下载不稳定，完整跑通需要网络好。
2. **内置官方二进制更新**：已更新到 `0.1.7433`（SHA 6fb2c67352294d8694270201f4db5c8f4151149085741668d95edbd19be9af82）；完整版 APK 已重打并安装，内置完整版 3431/3599 当前停止（用户不用）。
3. **包名**：目前仍是 `com.magpie.lite`（历史包名）；如果要求包名含 `lvshu`，需要做安装迁移方案，直接改名会导致旧数据不可用。
4. **隐藏后台**：开启后离开 App 会把最近任务移除，服务继续；再次打开可从桌面或通知进入。
5. **GitHub push**：本机 `git push` 偶发 TLS 错误；必要时可用 GitHub Contents API 更新单文件或重试。复制 remote 时不要把 token 留在 `.git/config`。
6. **折射/滚动错位**：v1.12.16 已修复并用虚拟屏截图验证（滚动后卡片内外背景连续；修复前卡片里会出现重复/错位的脸）。白色卡片边框仍在，那是玻璃边框不是折射；若 100% 透明时连边框也要消失，可再把边框透明度跟随透明度参数。

## 8. 上下文压缩摘要

- 项目：原生 Android Magpie Lite + DSH 转发插件 + Glass UI 工具包。
- 当前 App：v1.13.3 full（手机已安装）与 slim 均已构建；官方 Magpie 0.1.7433。
- 当前插件：dsh-magpie-forward 1.3.0（自动导入 + 模型页一键导入面板，走 DSH Remote），已收录进 awesome-dsh-mobile-plugins。
- 端口：Lite 3498；内置官方 3431/3599；插件版官方 3430/3499；转发器 3425。
- 安全：仓库/APK 不含个人 API key、GitHub token、keystore 密码；预设供应商 key 为空。
- 当前已修复的问题：滚动后卡片里背景错位/重影（看起来像折射）；根因是卡片部分滚出屏幕时 `drawGlassCrop` 源矩形被裁而目标矩形没裁，v1.12.16 已修复并虚拟屏验证。
- 用户偏好：安卓 UI 要统一风格（蓝色主色、玻璃效果要贯穿控件和弹窗、模糊/透明度/折射参数要一致生效）；APK 包名要求含 lvshu（当前历史包名例外）；签名要求 V1+V2+V3；开发要有日志、本地 git 仓库，打完包再单独打包源码并带交接文档。
