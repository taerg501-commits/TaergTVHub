# Taerg TV Hub — مشروع Android TV Launcher

## 1. بناء ملف APK (على كمبيوتر Windows)
1. ثبّت **Android Studio** (مجاني من Google).
2. فك ضغط هذا المجلد وافتح **`TaergTVHub`** من داخل Android Studio (**Open**).
3. انتظر دقايق لين يخلص تحميل Gradle.
4. من القائمة العلوية اضغط: **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
5. بيطلع لك الملف في:
   `TaergTVHub\app\build\outputs\apk\debug\app-debug.apk`

## 2. التثبيت على شاشة Xiaomi Google TV
في **PowerShell**:
```powershell
$adb = "C:\Users\taerg\AppData\Local\Microsoft\WinGet\Packages\Google.PlatformTools_Microsoft.Winget.Source_8wekyb3d8bbwe\platform-tools\adb.exe"
& $adb connect 192.168.1.28:5555
& $adb install -r "C:\Users\taerg\Downloads\TaergTVHub\app\build\outputs\apk\debug\app-debug.apk"
```

## 3. جعله الشاشة الرئيسية بأمان
```powershell
& $adb shell cmd package set-home-activity com.taerg.tvhome/.MainActivity
```

> **مهم جداً:** لا تعطّل `com.google.android.apps.tv.launcherx` بأمر `pm disable-user` عشان ما تفقد الإعدادات أو تطلع شاشة سوداء. خلّه مفعّل كاحتياطي آمن دائماً.

## 4. العودة للواجهة الأصلية بأي وقت
```powershell
& $adb shell cmd package set-home-activity com.google.android.apps.tv.launcherx/.HomeActivity
```
