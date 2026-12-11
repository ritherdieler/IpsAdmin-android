package com.dscorp.ispadmin.data.extensions

import org.junit.Assert.assertEquals
import org.junit.Test

// Pins the password hash the Core expects; the KMP port must produce the same bytes on every platform.
class Sha384Test {

    @Test
    fun `hashes the standard vectors as lowercase hex`() {
        assertEquals(
            "38b060a751ac96384cd9327eb1b1e36a21fdb71114be07434c0cc7bf63f6e1da274edebfe76f65fbd51ad2f14898b95b",
            "".encryptWithSHA384(),
        )
        assertEquals(
            "cb00753f45a35e8bb5a03d699ac65007272c32ab0eded1631a8b605a43ff5bed8086072ba1e7cc2358baeca134c825a7",
            "abc".encryptWithSHA384(),
        )
    }

    @Test
    fun `hashes non ASCII text as UTF-8`() {
        assertEquals(
            "8b8b16601e8e4cb0edc4d6a4aebfa568a5445747f41683624bfc5853dcd45da2a8dedb1997073e47e35e2adfd246271a",
            "contraseña".encryptWithSHA384(),
        )
        assertEquals(
            "47c75b8c6fa0d65a198f4dc3380c77bd19b1a059959d14a6eb06fd7ec10ae7a95b466c1cb64221501dd04aa4299ffba0",
            "Giga#2026 áé".encryptWithSHA384(),
        )
    }
}
