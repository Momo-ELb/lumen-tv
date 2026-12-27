# Lumen TV — règles R8 (release minifiée)
# ZXing (QR codes) et NanoHTTPD (serveur d'envoi local) : gardés entiers, ils sont petits.
-keep class com.google.zxing.** { *; }
-keep class fi.iki.elonen.** { *; }
# Lignes des traces de crash lisibles dans Crashlytics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
