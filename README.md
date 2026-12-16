# 瞬记 · Quick Recorder 2

点项目上的 ＋ 记录一次，点卡片查看该项目所有记录，点编辑修改项目、Emoji 和字段。点记录可单独编辑时间与各字段或删除。删除项目会同时删除其记录并解除快捷开关绑定。首页概览右上角可切换今日总数和最近两条记录。统计支持按项目筛选，展示月度活动日历、按月和按年图表。点日期可查看当天的记录，按时间从早到晚排列。月图每页 6 个月，年图每页 5 年，合计仅统计当前页。筛选后的首尾记录日期相距超过两年时显示年图。

在设置 → 控制中心，分别给瞬记 1、2、3 选择项目。Android 13 起可从应用请求添加开关，也可下拉系统快捷设置，进入编辑并拖入对应开关。点一次记录一次。绑定仅保存在此设备。

设置支持简体中文、繁體中文和英文。历史备份导出明文 JSON，导入会追加记录，重复导入会产生副本。卸载前请先备份。

[下载 APK](https://github.com/461c/quick-recorder2/raw/refs/heads/apk/QuickRecorder.apk) · [构建](https://github.com/461c/quick-recorder2/actions)

Android 12+，JDK 17、SDK 35、Gradle 8.9。运行 gradle testDebugUnitTest assembleRelease。CI 从 apk 分支的安装包读取上一版版本号，从 1.9 升至 2.0，此后每次发布 versionCode 与版本名的次版本各加一。安装包必须与 1.1 的证书指纹一致。原测试签名来自缓存，可用仓库密钥 RECORDER_JKS_BASE64 恢复同一份 JKS。密钥缺失或证书不符会停止发布。

界面组件、配色和导航改编自 [拾句](https://github.com/461c/get-your-mean)，保留 Apache 2.0 许可。

每次推送到 main 都会自动测试、构建并验证安装包签名，然后将 QuickRecorder.apk 和 SHA256SUMS 发布至 apk 分支。
