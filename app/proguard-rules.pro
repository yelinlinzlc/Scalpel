# Keep Shizuku user service + AIDL
-keep class com.scalpel.app.ShizukuUserService {
    public <init>();
    public <init>(android.content.Context);
}
-keep class com.scalpel.app.IUserService { *; }
-keep class com.scalpel.app.IUserService$Stub { *; }
-keep class rikka.shizuku.** { *; }
-keep class com.topjohnwu.superuser.** { *; }
