-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-repackageclasses ''
-dontwarn org.jetbrains.annotations.**
-keepclassmembers enum app.ftl.mppbuilder.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
