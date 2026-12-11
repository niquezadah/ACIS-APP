package cl.acis.app.data.remote

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.*

interface FieldApi {
    @GET("field/orders/{id}/history")
    suspend fun history(@Path("id") id: Long): List<Event>

    @GET("field/equipment")
    suspend fun equipment(@Query("site") site: String): List<Equipment>

    @PUT("field/equipment/{id}")
    suspend fun saveEquipment(@Path("id") id: String, @Body equipment: Equipment)

    @GET("field/catalog")
    suspend fun catalog(): List<Entry>

    @PUT("field/catalog/{id}")
    suspend fun entry(@Path("id") id: String, @Body item: Entry)

    @GET("field/orders")
    suspend fun orders(): List<Visit>

    @POST("field/orders")
    suspend fun create(@Body request: Write): Visit

    @PUT("field/orders/{id}")
    suspend fun update(@Path("id") id: Long, @Body request: Write): Visit

    @POST("field/orders/{id}/return")
    suspend fun returnForCorrection(@Path("id") id: Long, @Body request: Correction): Visit

    @DELETE("field/orders/{id}")
    suspend fun delete(@Path("id") id: Long, @Query("revision") rev: Long)

    @PUT("field/orders/{id}/photos/{hash}")
    suspend fun upload(@Path("id") id: Long, @Path("hash") hash: String, @Body image: RequestBody)

    @Streaming
    @GET("field/orders/{id}/photos/{hash}")
    suspend fun download(@Path("id") id: Long, @Path("hash") hash: String): ResponseBody
}
