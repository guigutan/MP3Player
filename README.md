# 听习 · ListenLoop

用于英语精听的离线安卓本地音频播放器。原生 Java，无第三方运行库、无广告、无需账号，无网络权限。支持 Android 6.0（API 23）及以上，目标 API 35。

## 使用

1. 安装 `downloads/ListenLoop-1.0.0.apk`，在系统提示时允许当前浏览器或文件管理器安装此应用。
2. 点击「打开本地音频」，通过系统文件选择器选择已下载的 MP3。系统也可能显示其他音频，能否播放取决于设备解码器。
3. 点击播放，在片段开始处设置 A，再在后面设置 B（至少间隔 0.3 秒），自动反复播放该段。
4. 可分别清除 A、B，或取消全部循环点。只有 A、B 都有效时才循环。
5. 拖动语速滑块选择 0.50–2.00×（步长 0.05×）；书签保存在当前文件下，点击书签会取消循环并跳转。

附加功能：前后 5 秒、每个文件的进度记忆、自动恢复上次文件（不自动播放）、带备注书签、5/15/30/60 分钟定时停止、音频焦点管理、拔出耳机暂停。

本版专注前台精听：切到后台、打开文件选择器或锁屏时暂停，回到应用后手动继续。AB 采用 40 毫秒检查和系统 seek，不保证采样级无缝，MP3 编码及设备可能引入边界延迟。旋转屏幕会保存并恢复进度，AB 点和定时器会重置。音频文件移动、删除或访问授权失效时需要重新选择。书签和进度仅在本机保存，卸载后清除。

## 网页

双击根目录 `index.html` 即可打开介绍及下载页。部署时上传 `index.html`、`website/`、`downloads/` 即可；页面无外部字体、脚本或 CDN 依赖。

## 编译

需要 Windows PowerShell、JDK 8+（推荐 JDK 8）和 Android SDK Platform 29+、Build Tools 29.0.3+。

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1 -SdkRoot 'C:\Android\Sdk' -JavaHome 'C:\path\to\jdk'
```

本机下载的工具位于 `.toolchain/`，已有 JDK 的情况下可直接运行 `./build.ps1`。构建使用 aapt → javac → d8 → zipalign → apksigner，不依赖 Gradle 或在线依赖解析。源码入口为 `app/src/main/java/cn/listenloop/player/MainActivity.java`。

首次构建会在 `.signing/local.jks` 生成本地签名密钥。APK 是可侧载的本地签名构建，未上架应用商店。密钥不在源码 ZIP 和 Git 中；请单独备份该目录，以便未来升级覆盖安装。公开的本地构建密码只用于个人构建；正式发布请更换自己的签名流程。若重新生成密钥，原安装不能直接覆盖升级。

## 验证

构建过程包含 Java 编译、DEX 转换和 APK 签名验证。具体执行结果见 `VERIFICATION.md`。真机验收：选择 MP3 → 播放 → 标记 AB 并观察重复 → 分别清除 → 调速并听音调 → 保存/跳转书签 → 退出重进检查进度 → 定时停止 → 锁屏/拔耳机检查暂停。

## 隐私与许可

应用不申请网络、麦克风或全部存储权限。只访问用户通过系统选择器授予的音频 URI。文件名、进度、书签及语速保存在应用私有 SharedPreferences。源码使用 MIT 许可，见 LICENSE；Android/JDK 构建工具遵循其各自许可，不包含于源码 ZIP。

