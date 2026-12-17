# Das Pull-Skript ruft DuoViewPull.block() per JavaScript-Interface auf; R8 darf die Methode nicht entfernen.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
