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
-keep class com.example.photo.engine.performance.** { *; }
-keep class com.example.photo.engine.update.UpdateCheckWorker { *; }

# Keep Room Database, DAOs, Entities, FTS4, Migrations & TypeConverters (required in R8 full mode)
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase {
    <init>();
    *;
}
-keep class * extends androidx.room.migration.Migration { *; }
-keep class * extends androidx.room.migration.AutoMigrationSpec { *; }
-keepclassmembers class * {
    @androidx.room.TypeConverter *;
}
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

# Keep Google ML Kit Text Recognition, Face Detection, GMS & LiteRT / TensorFlow Lite JNI
-keep class com.google.mlkit.** { *; }
-keep class com.google.mlkit.vision.face.** { *; }
-keep class com.google.mlkit.vision.segmentation.** { *; }
-keep class com.google.mlkit.vision.barcode.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.mlkit.**
-keep class com.google.ai.edge.litert.** { *; }
-keep class org.tensorflow.lite.** { *; }
-keepclassmembers class * {
    @org.tensorflow.lite.annotations.UsedByReflection *;
}

# Keep JSON / Serialization / Network / Coil Video & Cloud Sync models cleanly in R8
-keep class kotlinx.serialization.** { *; }
-keepattributes *Annotation*,InnerClasses
-keep,includedescriptorclasses class *$$serializer { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
    @kotlinx.serialization.Serializable <fields>;
}
-keep class okhttp3.** { *; }
-keep class retrofit2.** { *; }
-keep class coil.** { *; }
-keep class coil3.** { *; }
-dontwarn okhttp3.**
-dontwarn retrofit2.**
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}
-keep class com.example.photo.navigation.** { *; }
-keep class com.example.photo.engine.cloud.** { *; }
-keep class com.example.photo.engine.db.** { *; }
-keep class com.example.photo.model.** { *; }
-keep class com.example.photo.** { *; }

# Keep Media3 ExoPlayer, HLS/DASH/RTSP, Extractors, MediaSession & Jellyfin FFmpeg reflection renderers cleanly in Release R8
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-keep class androidx.media3.extractor.** { *; }
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.exoplayer.hls.** { *; }
-keep class androidx.media3.exoplayer.dash.** { *; }
-keep class androidx.media3.exoplayer.rtsp.** { *; }
-keep class androidx.media3.session.** { *; }
-keep class androidx.media3.ui.** { *; }
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
    *;
}
-keep class androidx.glance.** { *; }
-dontwarn androidx.glance.**
-dontwarn androidx.media3.**
-dontwarn kotlinx.coroutines.**
