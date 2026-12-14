# 文件格式转换 1.1.3

在 Android 设备上转换本地音频、视频和图片。目标格式以可搜索的底部弹窗显示。目录按视频、音频和图片分组，只显示当前构建和已选源文件可直接导出的格式。

工具箱提供视频压缩、提取音频、视频片段转 GIF、音视频粗剪、音量平滑和视频与音频合并。合并会使用新音轨替换原音轨，输出保留视频时长。任务页提供「待完成」和「已完成」页签。可从更多菜单打开终端日志或清空历史，也可单独删除记录。删除记录会移除对应日志，保留导出文件。

应用基于 [Legado with MD3](https://github.com/HapeLee/legado-with-MD3) 衍生的 Android 模板，使用 Kotlin、Jetpack Compose 和 Navigation 3。在「设置 → 外观」切换 Material 3、Miuix、Mochi、COUI 或 OxygenX。界面支持简体中文、英文及跟随系统。

1.1.3 将外观、性能、存储、高级和关于放在同一个设置页，移除了旧版主题配置的导入入口，修复了默认页面过渡闪白和液态玻璃导航拖到设置时的页面不同步问题。视频压缩、音频提取、可视化粗剪和音视频合并各自显示对应的操作按钮。

## 下载

从 [GitHub Releases](https://github.com/weskongxing/ffmpeg-android/releases/tag/v1.1.3) 下载 APK，最低支持 Android 8.0。

| 安装包 | 适用设备 |
|---|---|
| `ffmpeg-android-1.1.3-full.apk` | 同时包含 `arm64-v8a` 和 `x86_64`，不确定架构时可选此包 |
| `ffmpeg-android-1.1.3-arm64-v8a.apk` | 大多数搭载 64 位 ARM 芯片的 Android 手机和平板 |
| `ffmpeg-android-1.1.3-x86_64.apk` | 使用 x86_64 系统镜像的模拟器和设备 |

## 界面截图

以下截图取自 Android 15 上运行的 1.1.3。

| 转换首页 | 目标格式 | 工具箱 | 任务列表 | 设置 |
|---|---|---|---|---|
| <img src="docs/screenshots/home.png" width="210" alt="文件转换首页"> | <img src="docs/screenshots/formats.png" width="210" alt="可搜索的目标格式弹窗"> | <img src="docs/screenshots/toolbox.png" width="210" alt="音视频工具箱"> | <img src="docs/screenshots/tasks.png" width="210" alt="待完成和已完成任务列表"> | <img src="docs/screenshots/settings.png" width="210" alt="一级设置页面"> |

## 构建和安装

需要 JDK 21、Python 3.11+、Android SDK Platform 37.2 和 Build Tools 37.0.0。UI 子模块还需要 SDK 36、37.0 和 37.1。构建默认引擎前，请先按下文「重建精简引擎」生成本地 AAR。Android SDK 路径由 `ANDROID_HOME` 或 `local.properties` 指定。固定版本的 UI 源码、OxygenX 快照与校验清单位于 `modules/` 和 `vendor/`。

```powershell
python scripts/prepare-ui-forks.py --check
python scripts/prepare-ui-forks.py
.\gradlew.bat :app:assembleOptimized
adb connect 127.0.0.1:7555
adb -s 127.0.0.1:7555 shell getprop ro.product.cpu.abi
adb -s 127.0.0.1:7555 install -r app/build/outputs/apk/optimized/app-x86_64-optimized.apk
adb -s 127.0.0.1:7555 shell am start -n io.localmedia.ffmpeg.debug/io.legado.app.ui.main.MainActivity
```

如果 fork 的 Wrapper 不可用，`--gradle-coui` 和 `--gradle-mochi` 分别接受本机 Gradle 可执行文件的完整路径。开发机验证使用了 COUI 9.8.0 和 Mochi 9.1.0。其他系统使用 `./gradlew` 构建。优化测试包使用本机 Debug 签名，包名为 `io.localmedia.ffmpeg.debug`，支持 `x86_64` 和 `arm64-v8a`，最低 Android 8.0。COUI 要求 Android 14 或更新版本。

## 文件、任务与通知

- 打开媒体时使用系统文件选择器。若提供器只授予临时读取权限，应用会保存一份私有副本，供该任务及重试使用。
- Android 10 及以上默认导出到 `Download/FFmpeg`。旧系统使用应用导出目录，可从任务页打开或分享。在「设置 → 存储」可更换目录或清理闲置转码临时文件。任务输入副本和已导出的文件保留。
- 任务按提交顺序逐项执行，可切换短任务优先。线程数和硬件偏好适用于新任务。自动硬件加速会为设置了目标码率的 H.264 或 H.265 任务尝试 MediaCodec，失败时使用软件编码并记录原因。
- 后台处理通过 Android 前台服务运行。在「设置 → 高级 → 通知」可选择普通进度通知或 Android 16 及以上系统的实时通知。实时通知能否提升展示由系统和设备设置决定，条件不满足时使用普通进度通知。进程终止后可从任务页重新执行中断任务。

## 源码和许可

应用和模板保留 [GPL-3.0](LICENSE) 及上游署名。关于页提供开源项目链接和第三方许可证。

默认使用 Android NDK r28c 构建的精简 FFmpeg n8.1.3，配置见 [原生构建脚本](scripts/build-compact-ffmpeg.sh)。精简引擎保留本地转换、选文件和工具箱使用的编解码器与滤镜。非常见媒体如果无法识别，可通过 Gradle 的 `-PfullFfmpeg` 选项构建完整引擎版本。通用包包含两种架构，分架构包各包含一种。三者使用同一精简引擎，原生库按 16 KiB 对齐并留在 APK 内由系统直接加载。

优化包复用 Maven Central 的 `dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl:8.1.9` Java 与 JNI 包装层。原构件 SHA-256 为 `72094919ac812598ec3f77ba2631e5b2dbd50b1daa98dfa64e9fc565f2b52ede`。对应源码与文件选择器的 SAF 协议补丁由上游标注在 `corresponding-source/469e560`，提交为 `469e560b89a9ba4cab357d2c306c676b0c611745`。 [原构件](https://repo.maven.apache.org/maven2/dev/ffmpegkit-maintained/ffmpeg-kit-full-gpl/8.1.9/) · [包装层对应源码](https://github.com/ffmpegkit-maintained/ffmpeg/tree/corresponding-source/469e560)

### 重建精简引擎

准备下列归档并用表中的文件名保存到同一目录。依赖版本沿用上述 FFmpegKit 提交的 Android 8.1 LTS 源码清单。

| 归档 | 对应源码 |
|---|---|
| `engine-source.tar.gz` | [FFmpegKit 源码与 SAF 补丁](https://github.com/ffmpegkit-maintained/ffmpeg/archive/469e560b89a9ba4cab357d2c306c676b0c611745.tar.gz) |
| `ffmpeg.tar.gz` | [FFmpeg n8.1.3](https://github.com/arthenica/FFmpeg/archive/refs/tags/n8.1.3.tar.gz) |
| `x264.tar.gz` | [x264](https://github.com/arthenica/x264/archive/eaa68fad9e5d201d42fde51665f2d137ae96baf0.tar.gz) |
| `x265.tar.gz` | [x265 3.4](https://github.com/arthenica/x265/archive/refs/tags/3.4.tar.gz) |
| `vpx.tar.gz` | [libvpx 1.13.0](https://github.com/arthenica/libvpx/archive/refs/tags/v1.13.0.tar.gz) |
| `lame.tar.gz` | [LAME 3.100](https://github.com/arthenica/lame/archive/refs/tags/RELEASE__3_100.tar.gz) |
| `opus.tar.gz` | [Opus 1.4](https://github.com/arthenica/opus/archive/refs/tags/v1.4.tar.gz) |
| `ogg.tar.gz` | [libogg 1.3.5](https://github.com/arthenica/ogg/archive/refs/tags/v1.3.5.tar.gz) |
| `vorbis.tar.gz` | [libvorbis 1.3.7](https://github.com/arthenica/vorbis/archive/refs/tags/v1.3.7.tar.gz) |
| `theora.tar.gz` | [libtheora 1.1.1](https://github.com/arthenica/theora/archive/refs/tags/v1.1.1.tar.gz) |
| `amr.tar.gz` | [opencore-amr 0.1.6](https://github.com/arthenica/opencore-amr/archive/refs/tags/v0.1.6.tar.gz) |
| `speex.tar.gz` | [Speex 1.2.1](https://github.com/arthenica/speex/archive/refs/tags/Speex-1.2.1.tar.gz) |
| `aom.tar.gz` | [libaom 3.6.1](https://github.com/arthenica/libaom/archive/refs/tags/v3.6.1.tar.gz) |

在 Linux 或 WSL 中设置 `ANDROID_NDK_ROOT`，使用 make、CMake、autotools、NASM、pkg-config 和 Python 3。把 `ffmpeg-kit-full-gpl-8.1.9.aar` 与源码归档放一起，运行以下命令。

```bash
bash scripts/build-compact-ffmpeg.sh /path/to/archives /path/to/output
mkdir -p vendor/ffmpeg
cp /path/to/output/ffmpeg-compact.aar vendor/ffmpeg/ffmpeg-compact.aar
```
