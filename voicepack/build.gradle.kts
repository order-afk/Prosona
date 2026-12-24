// The voices of the Google Play bundle and of the -with-voice APK (scripts/bundled_voices.py stages the files, which git
// never holds). As an install-time pack Play installs it with the app as one more split: AssetManager reads it like any
// other asset, so the app needs no Play library and no permission. The lightweight APK never sees this module.
plugins {
    alias(libs.plugins.android.asset.pack)
}

assetPack {
    packName.set("voicepack")
    dynamicDelivery {
        deliveryType.set("install-time")
    }
}
