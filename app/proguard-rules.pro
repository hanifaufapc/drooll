# Melengkapi proguard-android-optimize.txt. Aturan untuk AppCompat, androidx.webkit, dan Activity sudah
# dibawa pustakanya masing-masing, dan override WebViewClient/WebChromeClient dipertahankan R8 sendiri
# karena menimpa method milik Android.

# Belum ada bridge JavaScript. Bila suatu saat ditambahkan, method-nya dipanggil dari halaman lewat nama.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Log debug dibuang dari build rilis, termasuk milik pustaka.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Stack trace tetap bisa diterjemahkan dengan app/build/outputs/mapping/release/mapping.txt.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
