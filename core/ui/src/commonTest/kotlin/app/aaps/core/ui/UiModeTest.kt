package app.aaps.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class UiModeTest {

    @Test
    fun fromStringRoundTripsAllEntries() {
        for (mode in UiMode.entries) {
            assertEquals(mode, UiMode.fromString(mode.stringValue))
        }
    }

    @Test
    fun fromStringMatchesExpectedWireValues() {
        assertEquals(UiMode.LIGHT, UiMode.fromString("light"))
        assertEquals(UiMode.DARK, UiMode.fromString("dark"))
        assertEquals(UiMode.TRUE_BLACK, UiMode.fromString("true_black"))
        assertEquals(UiMode.SYSTEM, UiMode.fromString("system"))
    }

    @Test
    fun fromStringFallsBackToSystemForUnknownOrNull() {
        assertEquals(UiMode.SYSTEM, UiMode.fromString(null))
        assertEquals(UiMode.SYSTEM, UiMode.fromString(""))
        assertEquals(UiMode.SYSTEM, UiMode.fromString("unknown_theme"))
    }
}
