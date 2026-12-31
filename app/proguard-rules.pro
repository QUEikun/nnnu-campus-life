# 自用项目：保留行号便于崩溃定位；JS 抓取脚本是字符串常量，不需要额外 keep
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# org.json 只按字段名反射/字符串取值，无模型类需要 keep
-dontwarn org.json.**

# WebView JavaScript bridges are called by their original method names.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
