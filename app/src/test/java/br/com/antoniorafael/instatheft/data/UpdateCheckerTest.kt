package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateCheckerTest {
    private val assets = listOf(
        "Instatheft-v1.10.2-arm64-v8a.apk",
        "Instatheft-v1.10.2-arm64-v8a.apk.sha256",
        "Instatheft-v1.10.2-armeabi-v7a.apk",
        "Instatheft-v1.10.2-x86_64.apk",
        "Instatheft-v1.10.2.apk",
        "Instatheft-v1.10.2.apk.sha256",
    )

    @Test
    fun `picks the apk for the device architecture`() {
        assertEquals("Instatheft-v1.10.2-arm64-v8a.apk", UpdateChecker.pickApk(assets, listOf("arm64-v8a", "armeabi-v7a", "armeabi")))
        assertEquals("Instatheft-v1.10.2-armeabi-v7a.apk", UpdateChecker.pickApk(assets, listOf("armeabi-v7a", "armeabi")))
        assertEquals("Instatheft-v1.10.2-x86_64.apk", UpdateChecker.pickApk(assets, listOf("x86_64", "x86")))
    }

    @Test
    fun `falls back to the universal apk, never another architecture`() {
        assertEquals("Instatheft-v1.10.2.apk", UpdateChecker.pickApk(assets, listOf("x86")))
        assertEquals("Instatheft-v1.9.1.apk", UpdateChecker.pickApk(listOf("Instatheft-v1.9.1.apk"), listOf("arm64-v8a")))
        assertNull(UpdateChecker.pickApk(listOf("Instatheft-v1.10.2-arm64-v8a.apk"), listOf("x86_64")))
    }
}
