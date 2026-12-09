package cl.acis.app.data.remote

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
