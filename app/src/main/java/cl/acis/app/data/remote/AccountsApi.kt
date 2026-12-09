package cl.acis.app.data.remote

import retrofit2.http.*

data class Profile(
    val id: String,
    val email: String,
    val name: String,
    val role: String,
    val scope: String
)

data class Session(val token: String, val expires: Long, val profile: Profile)
data class Credentials(
    val email: String = "",
    val password: String = "",
    val name: String = "",
    val recovery: String = ""
)

data class Recovery(val recovery: String)
data class Access(val role: String, val scope: String)
interface AccountsApi {
    @POST("accounts/login")
    suspend fun login(@Body c: Credentials): Session

    @POST("accounts/register")
    suspend fun register(@Body c: Credentials): Recovery

    @POST("accounts/recover")
    suspend fun recover(@Body c: Credentials): Recovery

    @GET("accounts/me")
    suspend fun me(): Profile

    @PATCH("accounts/me")
    suspend fun edit(@Body c: Credentials): Profile

    @POST("accounts/logout")
    suspend fun logout()

    @GET("accounts")
    suspend fun users(): List<Profile>

    @PUT("accounts/{id}/access")
    suspend fun access(@Path("id") id: String, @Body a: Access)
}
