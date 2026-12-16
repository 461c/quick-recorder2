# 瞬记 · Quick Recorder 2

点项目即可记录时间和次数，点「补充」或从统计明细补写内容。在设置中编辑各项目的字段，每行一个。移除字段后，已填写的值仍随原记录保留。数据只存在本机，卸载会清除。

[下载 APK](https://github.com/461c/quick-recorder2/raw/refs/heads/apk/QuickRecorder.apk) · [构建](https://github.com/461c/quick-recorder2/actions)

Android 8+，JDK 17、SDK 35、Gradle 8.9。运行 gradle testDebugUnitTest assembleRelease。CI 使用缓存的测试签名，缓存失效可能导致无法覆盖安装，请勿卸载以免丢失记录。

界面组件、配色和导航改编自 [拾句](https://github.com/461c/get-your-mean)，保留 Apache 2.0 许可。

每次推送到 main 都会自动测试、构建并验证安装包签名，然后将 QuickRecorder.apk 和 SHA256SUMS 发布至 apk 分支。
