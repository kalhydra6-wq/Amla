package com.amala.app

import com.amala.app.model.DeviceCategory
import com.amala.app.model.GearType
import org.junit.Assert.assertEquals
import org.junit.Test

class GearTypeTest {

    @Test
    fun `suggested gear type follows output category`() {
        assertEquals(GearType.IEM, GearType.suggest(DeviceCategory.WIRED))
        assertEquals(GearType.EARBUDS, GearType.suggest(DeviceCategory.BLUETOOTH))
        assertEquals(GearType.DAC, GearType.suggest(DeviceCategory.USB_DAC))
        assertEquals(GearType.SPEAKER, GearType.suggest(DeviceCategory.SPEAKER))
        assertEquals(GearType.OTHER, GearType.suggest(null))
    }

    @Test
    fun `unknown keys fall back to other`() {
        assertEquals(GearType.OTHER, GearType.fromKey("nonsense"))
        assertEquals(GearType.IEM, GearType.fromKey("IEM"))
    }
}
