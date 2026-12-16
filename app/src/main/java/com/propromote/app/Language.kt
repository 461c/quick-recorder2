package com.propromote.app

import androidx.compose.runtime.compositionLocalOf

internal val LocalLanguage = compositionLocalOf { UiLanguage.SIMPLIFIED }

internal enum class UiLanguage(val tag: String, val label: String) {
    SIMPLIFIED("zh-Hans", "简体"),
    TRADITIONAL("zh-Hant", "繁體"),
    ENGLISH("en", "English");

    operator fun get(source: String): String {
        if (this == SIMPLIFIED) return source
        val translation = translations[source] ?: return source
        return if (this == TRADITIONAL) translation.first else translation.second
    }

}

private val translations = mapOf(
    "系统" to Pair("系統", "System"),
    "跟随系统" to Pair("跟隨系統", "System"),
    "深色" to Pair("深色", "Dark"),
    "浅色" to Pair("淺色", "Light"),
    "设置" to Pair("設定", "Settings"),
    "外观" to Pair("外觀", "Appearance"),
    "选择喜欢的颜色和显示方式" to Pair("選擇喜歡的顏色和顯示方式", "Choose your colors and display mode"),
    "主题颜色" to Pair("主題顏色", "Theme color"),
    "紫色" to Pair("紫色", "Purple"),
    "蓝色" to Pair("藍色", "Blue"),
    "绿色" to Pair("綠色", "Green"),
    "橙色" to Pair("橙色", "Orange"),
    "红色" to Pair("紅色", "Red"),
    "粉色" to Pair("粉色", "Pink"),
    "青色" to Pair("青色", "Teal"),
    "靛色" to Pair("靛色", "Indigo"),
    "棕色" to Pair("棕色", "Brown"),
    "跟随系统颜色" to Pair("跟隨系統顏色", "Use system colors"),
    "已选" to Pair("已選", "Selected"),
    "系统颜色" to Pair("系統顏色", "System colors"),
    "显示模式" to Pair("顯示模式", "Display mode"),
    "历史备份" to Pair("歷史備份", "History backup"),
    "导入或导出历史记录和收藏" to Pair("匯入或匯出歷史紀錄和收藏", "Import or export history and favorites"),
    "项目仓库" to Pair("專案儲存庫", "Project repository"),
    "返回设置" to Pair("返回設定", "Back to settings"),
    "删除" to Pair("刪除", "Delete"),
    "导出历史" to Pair("匯出歷史", "Export history"),
    "导出的 JSON 文件为明文，请妥善保管。" to Pair("匯出的 JSON 檔案為明文，請妥善保管。", "The JSON file is unencrypted. Store it securely."),
    "导出" to Pair("匯出", "Export"),
    "导入历史" to Pair("匯入歷史", "Import history"),
    "从 JSON 备份中追加记录" to Pair("從 JSON 備份中新增紀錄", "Add entries from a JSON backup"),
    "不会覆盖已有记录。重复导入会生成副本。" to Pair("不會覆寫現有紀錄。重複匯入會產生副本。", "Existing entries are kept. Importing again creates duplicates."),
    "导入" to Pair("匯入", "Import"),
    "这里还没有记录" to Pair("這裡還沒有紀錄", "No history yet"),
    "返回" to Pair("返回", "Back"),
    "取消收藏" to Pair("取消收藏", "Remove from favorites"),
    "收藏" to Pair("收藏", "Add to favorites"),
    "取消" to Pair("取消", "Cancel"),
    "语言" to Pair("語言", "Language"),
    "保存项目、记录、自定义字段和收藏" to Pair("儲存專案、紀錄、自訂欄位和收藏", "Save projects, entries, custom fields and favorites"),
    "时间" to Pair("時間", "Time"),
    "编辑" to Pair("編輯", "Edit"),
    "瞬记" to Pair("瞬記", "Quick Recorder"),
    "保存失败" to Pair("儲存失敗", "Could not save"),
    "导入成功" to Pair("匯入成功", "Import complete"),
    "导出成功" to Pair("匯出成功", "Export complete"),
    "备份操作失败" to Pair("備份操作失敗", "Backup failed. Check the file and storage."),
    "统计" to Pair("統計", "Stats"),
    "记录" to Pair("紀錄", "Record"),
    "今天" to Pair("今天", "Today"),
    "次记录" to Pair("次紀錄", "entries"),
    "新项目" to Pair("新專案", "New project"),
    "创建项目后，点加号记录一次。" to Pair("建立專案後，點加號記錄一次。", "Create a project, then tap + to log an entry."),
    "已记录" to Pair("已記錄", "Logged"),
    "查看" to Pair("檢視", "View"),
    "记录一次" to Pair("記錄一次", "Log once"),
    "最近记录" to Pair("最近紀錄", "Recent entries"),
    "全部" to Pair("全部", "All"),
    "近 7 天" to Pair("近 7 天", "Last 7 days"),
    "共 %d 次" to Pair("共 %d 次", "Total: %d"),
    "项目设置" to Pair("專案設定", "Project settings"),
    "项目名称" to Pair("專案名稱", "Project name"),
    "已有同名项目" to Pair("已有同名專案", "Name already used"),
    "自定义字段" to Pair("自訂欄位", "Custom fields"),
    "每行一个字段，留空只计次。已填内容会保留。" to Pair("每行一個欄位，留空只計次。已填內容會保留。", "One field per line. Leave blank to count only. Existing values are kept."),
    "保存" to Pair("儲存", "Save"),
    "备忘录" to Pair("備忘錄", "Memo"),
    "视频链接" to Pair("影片連結", "Video link"),
    "未填写" to Pair("未填寫", "Empty"),
    "无法打开链接" to Pair("無法開啟連結", "Unable to open link"),
    "打开链接" to Pair("開啟連結", "Open link"),
    "删除这条记录？" to Pair("刪除這筆紀錄？", "Delete this entry?"),
    "我的收藏" to Pair("我的收藏", "Favorites"),
)
