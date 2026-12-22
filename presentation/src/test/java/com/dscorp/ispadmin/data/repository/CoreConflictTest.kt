package com.dscorp.ispadmin.data.repository

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class CoreConflictTest {

    private fun error(code: Int, body: String): Response<String> =
        Response.error(code, body.toResponseBody("application/json".toMediaType()))

    @Test
    fun `a 409 carries the Core message`() {
        val thrown = runCatching { error(409, """{"status":409,"message":"Este ticket de recojo no se cierra a mano."}""").successOrCoreConflict() }
            .exceptionOrNull()
        assertTrue(thrown is CoreConflictException)
        assertEquals("Este ticket de recojo no se cierra a mano.", thrown?.message)
    }

    @Test
    fun `a 409 without a message falls back to a clear text`() {
        val thrown = runCatching { error(409, "not json").successOrCoreConflict() }.exceptionOrNull()
        assertTrue(thrown is CoreConflictException)
        assertEquals(CoreConflictException.FALLBACK, thrown?.message)
    }

    @Test
    fun `other failures stay generic and success returns the body`() {
        val thrown = runCatching { error(500, """{"message":"boom"}""").successOrCoreConflict() }.exceptionOrNull()
        assertFalse(thrown is CoreConflictException)
        assertEquals("ok", Response.success("ok").successOrCoreConflict())
    }
}
