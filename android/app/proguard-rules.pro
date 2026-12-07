-keep class org.signal.libsignal.** { *; }

-keep,includedescriptorclasses class net.zetetic.database.** { *; }
-keep,includedescriptorclasses interface net.zetetic.database.** { *; }
-keepclasseswithmembernames class net.zetetic.database.** {
    native <methods>;
}

-keep @androidx.room.Database class * { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keepclassmembers class * {
    @androidx.room.TypeConverter <methods>;
}
-keepattributes *Annotation*

-keep class **$$serializer { *; }
-keep class com.lnight.valence.protocol.frame.ServerFrameSerializer { *; }
-keep class com.lnight.valence.protocol.frame.UnknownServerFrameSerializer { *; }

-keep,allowshrinking class ** extends androidx.camera.core.impl.Quirk
-keep public class androidx.camera.camera2.Camera2Config$DefaultProvider { *; }
-keepclassmembers class * extends android.hardware.camera2.CameraCaptureSession$CaptureCallback {
    public void onReadoutStarted(android.hardware.camera2.CameraCaptureSession,android.hardware.camera2.CaptureRequest,long,long);
}
-keep class com.google.zxing.MultiFormatReader { *; }
-keep class com.google.zxing.qrcode.QRCodeReader { *; }
