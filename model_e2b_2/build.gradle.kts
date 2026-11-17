plugins {
    id("com.android.asset-pack")
}

assetPack {
    packName.set("model_e2b_2")
    dynamicDelivery {
        deliveryType.set("on-demand")
    }
}
