package com.dscorp.ispadmin.data.datasource.remote

import retrofit2.http.GET

/** Core catalog of «¿Cómo llegó el cliente?»; older Cores answer 404. */
interface AcquisitionChannelApi {
    @GET("subscription/acquisition-channels")
    suspend fun channels(): List<AcquisitionChannelResponse>
}

data class AcquisitionChannelResponse(val code: String = "", val label: String = "")
