# OkHttp/Okio detectan la plataforma por reflexión; sin esto R8 puede quitarlas.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keep class okhttp3.internal.platform.** { *; }
-keep class org.conscrypt.** { *; }
-keep class org.bouncycastle.** { *; }
-keep class org.openjsse.** { *; }

# El puente JS de PoToken se llama por nombre desde el WebView.
-keepclassmembers class com.droxm.musica.data.PoToken$Bridge {
    @android.webkit.JavascriptInterface <methods>;
}

# NewPipeExtractor corre el JavaScript del reproductor con Rhino.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn com.google.re2j.**
