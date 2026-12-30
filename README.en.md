# ThorFit for AYN Thor

ThorFit can reduce side bars in some portrait apps on the AYN Thor's lower screen. It applies two Android orientation overrides per package. Both displays are affected. This is an independent project with a Chinese interface.

**Source available · Noncommercial use only** · [Full license](LICENSE)

Free personal use, study, modification and noncommercial sharing are allowed. Commercial use is prohibited, including resale, paid downloads, ad revenue, commercial preinstallation, paid setup and internal business use. Include the license and complete corresponding source or a free working link with any APK. Publicly distributed modifications must be documented and published with source under the same terms. [Third-party licenses](vendor/Shizuku.LICENSE) still apply.

[Download v1.0 APK](downloads/ThorFit-1.0.apk?raw=true) · [SHA-256](downloads/SHA256SUMS) · [中文说明与构建步骤](README.md)

## Getting started

1. Enable **Force landscape** on the Thor. Keep it on while using the overrides.
2. Start [Shizuku](https://shizuku.rikka.app/) and install ThorFit. Tap **连接 Shizuku** and approve the request. No root is required.
3. Save your work. Select one app and choose **应用全屏**. Changing these settings may close the app. Reopen it and check both screens. **已适配** means both flags are enabled. Actual results depend on the app.
4. To undo, select the same app and tap **恢复默认**. This also removes any earlier ADB overrides for these two flags. Restore defaults before uninstalling if you want to undo the changes.

## Known limitation in v1.0

Turning off Force landscape leaves the overrides in place. The upper screen can appear upside down and the lower screen may stop returning to its original portrait orientation. Restore defaults for the affected apps before switching Force landscape off. The app does not monitor changes in the background.

Tested with QQ on AYN Thor running Android 13. Changes persisted across a reboot in that test. Other firmware may lack one or both flags. No network, accessibility or overlay permissions are requested. The tool does not modify the display resolution or density.

## Development

Run `bash test.sh` with JDK 21. To build your own APK, follow the commands in [the build guide](README.md#代码与构建). Use your own signing key. The release key is private. The Shizuku API license is included in [vendor](vendor/Shizuku.LICENSE).
