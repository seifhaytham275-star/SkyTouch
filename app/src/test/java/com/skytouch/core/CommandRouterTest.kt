package com.skytouch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandRouterTest {
    @Test fun routesDirectAppLaunch() {
        assertEquals(LocalCommand.OpenApp("chrome"), CommandRouter.route("Open Chrome"))
    }

    @Test fun doesNotStealCompoundTaskAsAppLaunch() {
        assertNull(CommandRouter.route("open Chrome and search for weather"))
    }

    @Test fun routesTaskCancellation() {
        assertEquals(LocalCommand.Stop, CommandRouter.route("Cancel task"))
        assertEquals(LocalCommand.Stop, CommandRouter.route("إلغاء المهمة"))
    }

    @Test fun routesOverlayCommands() {
        assertEquals(LocalCommand.HideOverlay, CommandRouter.route("close yourself"))
        assertEquals(LocalCommand.ShowOverlay, CommandRouter.route("open SkyDive"))
        assertEquals(LocalCommand.ShowOverlay, CommandRouter.route("افتح سكاي دايف"))
    }

    @Test fun routesSearchAndMemoryCommands() {
        assertEquals(LocalCommand.Search("cats"), CommandRouter.route("search for cats"))
        assertEquals(LocalCommand.Remember("use Arabic replies"), CommandRouter.route("remember use Arabic replies"))
    }

    @Test fun normalizesWhitespaceAndCase() {
        assertEquals(LocalCommand.Home, CommandRouter.route("  HOME   "))
    }
}
