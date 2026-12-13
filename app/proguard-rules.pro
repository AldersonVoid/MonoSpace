-keep class top.niunaijun.blackbox.** { *; }
-keep class black.** { *; }
-keep class me.weishu.reflection.** { *; }
-keep class com.monospace.cloner.MonoSpaceApp { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-dontwarn top.niunaijun.blackbox.**
-dontwarn black.**
-dontwarn me.weishu.reflection.**
