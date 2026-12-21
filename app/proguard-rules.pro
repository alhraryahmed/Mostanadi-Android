# Tesseract4Android native bridge
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }

# PDFBox Android resources
-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.bouncycastle.**

# Android Keystore & Crypto
-keepclassmembers class ly.mostanadi.app.core.crypto.** { *; }
