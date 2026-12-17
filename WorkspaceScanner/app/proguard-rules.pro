# OpenCV's Java layer is called from native code (JNI) by class/method name.
-keep class org.opencv.** { *; }
-dontwarn org.opencv.**
