# 构建没事儿

本仓库发布的是 1.5 系列最终版 **1.5.1**，包名 `local.mei`，版本代码 19。最低 Android 8.0（API 26），目标 API 35。

## 直接安装

从 [GitHub Releases](https://github.com/manzktiatot-hub/meishier/releases/latest) 下载 `meishier-1.5.1.apk`。安装前可在 macOS 上用 `shasum -a 256 meishier-1.5.1.apk` 核对原版文件。

```text
aedf9e3a2aebc6c630b17c74e574d06959a1d5acdbbb46a39e7ff4d31913f631
```

这是原始签名安装包的校验值。自行编译会使用不同签名，文件校验值也会不同。

## 从源码编译

在 macOS 或 Linux 上准备 Bash、JDK 17、Android SDK Platform 35、Build Tools 35.0.0、OpenSSL 和 zip。测试脚本还会用到 curl 和 shasum。无需 Gradle。

如果装好了 Android SDK Command-line Tools，可以在仓库根目录执行以下命令。先把第一行的路径改为你的 SDK 目录。

```bash
export ANDROID_HOME="$HOME/Library/Android/sdk"
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-35" "build-tools;35.0.0"
bash build.sh
```

已有上述 SDK 组件时可跳过第二行。其他 Build Tools 版本可通过 `BUILD_TOOLS_VERSION` 指定。构建产物在 `outputs/没事儿.apk`。构建脚本会核验签名并列出申请的权限。第一次构建会自动生成本地签名，密钥和随机口令仅保存在 `.sign/`，请妥善保存，不要提交。

自行签名的包无法直接覆盖原版。开发时可以用另一台测试设备，或在分支中更改应用包名并相应调整组件声明。不要为了更新误删自己的数据。

## 验证修改

```bash
bash scripts/test.sh
```

首次会下载并核验一个 Android JSON 兼容库。之后常规测试使用本地模拟数据，覆盖队列补充、上滑与回看、断源恢复、升级去重、内容筛选、视频比例、图片和参考价解析。模拟测试不代表实网供给速度。

只有要检查来源变化时才运行 `bash scripts/test.sh --live`。它会访问第三方网站。附加 `--sample` 会请求较多资料，通常不需要。

真机验收可以先试一件事。停在同一条视频上等它播完，确认它自己重播。上滑两次、下滑一次，再回到首页重新进入，确认看到的是刚才那条。在慢网下留意有没有黑屏闪烁。macOS 上如已安装 Swift，可用 `bash scripts/check-transition.sh 录屏.mp4` 辅助检查。请勿提交含私人信息的录屏。

## 可选工具

- `python3 scripts/credits.py` 生成本地的来源与署名清单。
- `python3 scripts/pack_photos.py` 重新下载并压缩食材照片，依赖 curl 和 ffmpeg。仓库已包含 WebP，普通构建无需执行。
- `java -Djava.awt.headless=true scripts/Logo.java` 重新生成矢量图标和预览图。
