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
        assertEquals(LocalCommand.Search("NASA launch schedule"), CommandRouter.route("search for NASA launch schedule"))
        assertEquals(LocalCommand.Remember("Use Arabic Replies"), CommandRouter.route("remember Use Arabic Replies"))
    }

    @Test fun normalizesWhitespaceAndCase() {
        assertEquals(LocalCommand.Home, CommandRouter.route("  HOME   "))
    }
}
