# R8 / ProGuard Keep Rules for Intelligence (com.example.photo)

# Keep Kotlin metadata, reflection attributes, and stdlib multi-file facades safely
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,RuntimeVisibleTypeAnnotations
-keep class kotlin.Metadata { *; }
-keep class kotlin.text.** { *; }

# Keep AndroidX App Startup Initializers (full constructor + methods under R8 full mode)
-keep class androidx.startup.** { *; }
-keep class * implements androidx.startup.Initializer {
    public <init>();
    *;
}

# Keep WorkManager Workers & WorkDatabase (including constructors)
-keep class androidx.work.** { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.photo.engine.performance.AutoIndexWorker { *; }
-keep class com.example.photo.engine.performance.ScreenshotScanWorker { *; }
-keep class com.example.photo.engine.update.UpdateCheckWorker { *; }

# Keep Room Database, DAOs, Entities, FTS4, generated _Impl classes AND their constructors (required in R8 full mode)
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase {
    <init>();
    *;
}
-keep class * extends androidx.room.migration.AutoMigrationSpec { *; }
-keep class androidx.work.impl.WorkDatabase* { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Fts4 class * { *; }
-keep @androidx.room.Dao interface * { *; }
-dontwarn androidx.room.paging.**

# Keep ViewModels & AndroidViewModel reflection constructors
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}

# Keep DataStore & Protobuf / Preferences serializers
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite { *; }
-keep class androidx.datastore.** { *; }

# Keep Google ML Kit Text Recognition, GMS & LiteRT / TensorFlow Lite JNI
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.mlkit.**
-keep class com.google.ai.edge.litert.** { *; }
-keep class org.tensorflow.lite.** { *; }
-keepclassmembers class * {
    @org.tensorflow.lite.annotations.UsedByReflection *;
}

# Keep JSON / Network / Serialization models & app package classes
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
    @kotlinx.serialization.Serializable <fields>;
}
-keep class com.example.photo.** { *; }
