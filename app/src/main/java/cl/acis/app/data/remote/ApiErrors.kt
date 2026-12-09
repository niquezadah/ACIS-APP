package cl.acis.app.data.remote

import retrofit2.HttpException

internal fun connectionMessage(error: Exception) = when ((error as? HttpException)?.code()) {
    400 -> "Revisa los datos ingresados."
    401 -> "Revisa tus credenciales o vuelve a iniciar sesión."
    403 -> "Tu cuenta no tiene permiso para esa acción."
    409 -> "El registro cambió o ya existe. Revisa los datos."
    else -> "No se pudo conectar con el servidor. Comprueba la conexión e intenta de nuevo."
}
