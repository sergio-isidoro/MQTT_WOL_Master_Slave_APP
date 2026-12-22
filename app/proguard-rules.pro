# Add project specific ProGuard rules here.
# Keep Eclipse Paho MQTT classes and resources
-keep class org.eclipse.paho.client.mqttv3.** { *; }
-dontwarn org.eclipse.paho.**
-dontwarn javax.naming.**
-dontwarn java.lang.management.**

# Keep ZXing QR code classes
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# Keep CameraX classes
-keep class androidx.camera.** { *; }

# Keep app models, services, receivers, and widgets
-keep class com.example.model.** { *; }
-keep class com.example.service.** { *; }
-keep class com.example.receiver.** { *; }
-keep class com.example.widget.** { *; }

# Preserve line numbers for readable crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
