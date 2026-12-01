# Project R8 / ProGuard keep rules (mirrored in app/src/main/keepRules/rules.keep for AGP optimization DSL)

-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.photo.engine.performance.AutoIndexWorker { *; }
-keep class com.example.photo.engine.performance.ScreenshotScanWorker { *; }
-keep class com.example.photo.engine.update.UpdateCheckWorker { *; }

-keep class com.example.photo.MainActivity { *; }
-keep class com.example.photo.engine.service.ScanForegroundService { *; }
-keep class com.example.photo.engine.service.ScanActionReceiver { *; }

-keep class androidx.datastore.** { *; }
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite { *; }

-keep class com.example.photo.model.** { *; }
-keep class com.example.photo.navigation.** { *; }
-keep class com.example.photo.engine.update.GitHubReleaseInfo { *; }
-keep class com.example.photo.engine.update.UpdateCheckResult { *; }
-keep class com.example.photo.engine.update.UpdateUiState { *; }
-keep class com.example.photo.engine.update.UpdateUiState$* { *; }
-keep class com.example.photo.engine.search.** { *; }

-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_common.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
-keep class org.tensorflow.lite.** { *; }
-keepclassmembers class * {
    @org.tensorflow.lite.annotations.UsedByReflection *;
}
