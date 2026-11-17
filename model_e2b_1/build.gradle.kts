plugins {
    id("com.android.asset-pack")
}

assetPack {
    packName.set("model_e2b_1")
    dynamicDelivery {
        deliveryType.set("on-demand")
    }
}
