# ThorFit · 索尔全屏助手

让部分竖屏应用在 AYN Thor 的下屏横向铺满，减少左右黑边。支持逐个或批量设置，随时恢复默认。非 AYN 官方项目。

**源码公开 · 仅限非商业使用**　[许可全文](LICENSE)

可以免费自用、学习、修改和分享。禁止商业使用，包括倒卖、收费下载、广告变现、商业预装、付费代装和企业经营中的内部部署。分享 APK 时须附上许可及完整对应源码或免费有效的源码链接。公开发布修改版须注明改动并按相同条款公开源码。第三方组件遵循[各自许可](vendor/Shizuku.LICENSE)。

**[下载 Android 安装包 v1.0](downloads/ThorFit-1.0.apk?raw=true)** · [校验值](downloads/SHA256SUMS) · [更新记录](CHANGELOG.md) · [English](README.en.md)

> **请保持索尔自带的「强制横屏」开启。** v1.0 的方向覆盖会一直保留。需要关闭强制横屏时，请先在助手里选中相关应用，点「恢复默认」。否则上屏可能倒置，下屏也可能无法恢复朝右的竖屏方向。

## 适用环境

- AYN Thor，Android 13，已用 QQ 进行实机测试。应用需要系统支持下列两个方向兼容项，其他机型和固件上的表现可能不同。
- 需要运行并授权 [Shizuku](https://shizuku.rikka.app/zh-hans/)。无需 Root。助手不申请联网、无障碍或悬浮窗权限，无需后台常驻。
- 仅从可信来源安装。应用包名为 `app.thorfit`。Shizuku 允许应用以较高权限执行命令，助手只操作下面两项方向覆盖。

## 第一次用

1. 开启索尔自带的「强制横屏」。关闭时，上屏可能倒置。
2. 安装 `ThorFit-1.0.apk`。启动 Shizuku，回到助手点「连接 Shizuku」并允许授权。
3. 等状态读完。之前用 ADB 成功设置过的 QQ 应该显示「已适配」。无需再点一次。长按应用查看两个开关。
4. 搜索一个有左右黑边的应用，勾选后点「应用全屏」。请先保存工作或游戏进度，确认时系统可能终止这个应用。重新打开它，分别检查下屏、上屏和触摸位置。确认正常后再试其他应用。
5. 要撤销时，选择对应应用并点「恢复默认」。这会清除两项覆盖，包括之前用 ADB 写入的同名设置。若要保留 QQ 现有适配，请勿对它恢复默认。

## 状态与范围

- 只列出当前用户可见、可从桌面启动的第三方应用，不列出系统应用、Shizuku 和助手本身。短按勾选，再按取消。可以跨搜索结果选择，「已选」页可核对名单。手柄可用方向键和 A 键操作。
- 「默认」表示两项均未覆盖。「已适配」表示两项均开启。「自定义」表示其他组合。「未读取」时禁止写入。不能仅根据系统状态断定某个应用已经铺满。
- 两项设置作用于整个应用，影响上下屏。不修改系统分辨率、DPI、旋转锁、全局黑边比例，也不会自动开启索尔的强制横屏。对于视频自身黑边、游戏画布比例、应用内部固定布局以及 QQ 的卡死或分享问题，不保证有效。
- 在 AYN Thor 上对 QQ 的测试表明重启后仍保留。重启后若只用 QQ，无需打开助手。要改设置或检查状态时，先确认 Shizuku 正在运行。卸载助手不会主动撤销设置。
- 每个应用单独检查、写入并回读。已符合的应用跳过。遇到错误会尝试把当前应用恢复到操作前状态，已经成功的其他应用保留。进程被系统强制中止或连接中断时可能只写入一项，重新连接并刷新后检查。若显示缺少兼容项，系统没有返回所需的两个 ID，不会强行写入。

## 工作原理

助手通过 Shizuku 读取 `dumpsys platform_compat`，按包名写入或清除以下 Android 兼容项。它不修改目标应用的安装包。

| 编号 | Android 名称 |
| --- | --- |
| 265464455 | `OVERRIDE_ANY_ORIENTATION` |
| 266124927 | `OVERRIDE_LANDSCAPE_ORIENTATION_TO_REVERSE_LANDSCAPE` |

## 连接提示

首次授权后若显示连接超时，请等 Shizuku 显示正在运行后，返回助手重新连接。若反复显示“系统没有返回兼容项”，在 Mac 上先检查系统是否列出两项。模拟器或其他系统版本可能不提供这些开关。

```sh
adb shell dumpsys platform_compat | grep -E 'ChangeId\((265464455|266124927);'
```

无法连接 Shizuku 时，也可用已连通 ADB 的 Mac 按应用手动设置。把以下示例中的 QQ 包名替换成要适配的应用包名。已适配的 QQ 不用重复执行。

```sh
adb shell am compat enable 265464455 com.tencent.mobileqq
adb shell am compat enable 266124927 com.tencent.mobileqq
```

## ADB 备用撤销方法

如果某个应用改完无法使用，助手又打不开，在 Mac 已连接 ADB 后执行以下两条命令。以 QQ 为例，操作其他应用时请使用实际包名。

```sh
adb shell am compat reset 266124927 com.tencent.mobileqq
adb shell am compat reset 265464455 com.tencent.mobileqq
```

## 代码与构建

- `MainActivity.java` 负责应用枚举、授权、批量确认和进度。`Bridge.java` 通过 Shizuku UserService 执行固定命令。`Compat.java` 解析系统状态，限制可操作的 ID，并负责回读和失败回退。
- 测试使用 JDK 21，运行 `bash test.sh`。它使用合成的系统输出和模拟设备，无需连接手机。
- 构建使用 JDK 21、Android SDK Platform 34、Build Tools 34.0.0、Python 3、zip、unzip、curl。首次运行会下载 Google Maven 的 R8 8.7.18 并校验摘要。也可先设置 R8_JAR 指向该版本。vendor 目录包含 Maven Central 的 dev.rikka.shizuku 的 aidl、api、shared、provider 四个 13.1.5 版 AAR，许可见 Shizuku.LICENSE。
- 使用自己的 PKCS12 密钥重新签名时，与发布包的签名不同，无法直接覆盖安装。请妥善保管自己的密钥，勿将密钥或密码文件打进源码包。

```bash
export ANDROID_JAR="$ANDROID_HOME/platforms/android-34/android.jar"
export BUILD_TOOLS="$ANDROID_HOME/build-tools/34.0.0"
export THOR_KEYDIR="$HOME/.thorfit-local-signing"
mkdir -p "$THOR_KEYDIR"
chmod 700 "$THOR_KEYDIR"
# 以下两步只做一次。已有密钥时不要覆盖密码文件。
(umask 077; openssl rand -hex 24 > "$THOR_KEYDIR/pass")
keytool -genkeypair -alias thorfit -storetype PKCS12 -keystore "$THOR_KEYDIR/key.p12" \
  -storepass:file "$THOR_KEYDIR/pass" -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=ThorFit Local"
bash test.sh
bash build.sh
```

生成文件在 `build/ThorFit-1.0.apk`。脚本检查签名和 ZIP 对齐。
