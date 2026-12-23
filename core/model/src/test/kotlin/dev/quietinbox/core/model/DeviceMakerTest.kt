package dev.quietinbox.core.model

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class DeviceMakerTest : FunSpec({
    test("a sub-brand gets the steps of the maker whose settings app it ships") {
        DeviceMaker.of("Xiaomi", "POCO") shouldBe DeviceMaker.XIAOMI
        DeviceMaker.of("Xiaomi", "Redmi") shouldBe DeviceMaker.XIAOMI
        DeviceMaker.of("OnePlus", "OnePlus") shouldBe DeviceMaker.OPPO
        DeviceMaker.of("realme", "realme") shouldBe DeviceMaker.OPPO
        DeviceMaker.of("vivo", "iQOO") shouldBe DeviceMaker.VIVO
        DeviceMaker.of("HONOR", "HONOR") shouldBe DeviceMaker.HUAWEI
        DeviceMaker.of("INFINIX MOBILITY LIMITED", "Infinix") shouldBe DeviceMaker.TRANSSION
        DeviceMaker.of("samsung", "samsung") shouldBe DeviceMaker.SAMSUNG
    }

    test("a maker without known steps gets the general advice") {
        DeviceMaker.of("Google", "google") shouldBe DeviceMaker.OTHER
        DeviceMaker.of("", "") shouldBe DeviceMaker.OTHER
    }
})
