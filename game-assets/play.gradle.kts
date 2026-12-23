plugins {
    id("com.android.asset-pack")
}
assetPack {
    packName.set("game_assets")
    dynamicDelivery {
        deliveryType.set("install-time")
    }
}
