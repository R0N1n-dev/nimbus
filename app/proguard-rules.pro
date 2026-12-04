# libtorrent4j reaches native code through JNA; R8 must not rename or strip it.
-keep class org.libtorrent4j.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-dontwarn com.sun.jna.**
-dontwarn org.libtorrent4j.**
