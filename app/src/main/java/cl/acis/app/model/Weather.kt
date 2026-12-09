package cl.acis.app.model

internal fun forecastText(rain: Double, wind: Double): String {
    val advice = if (rain > 0 || wind >= 40) "Revisa la visita exterior. " else ""
    return "${advice}Lluvia: $rain mm · Viento máximo: $wind km/h. Fuente: Open-Meteo."
}
