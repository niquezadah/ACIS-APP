package cl.acis.app.data.remote

import cl.acis.app.BuildConfig
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class Network(
    token: String = "",
    fieldUrl: String = BuildConfig.FIELD_URL,
    accountsUrl: String = BuildConfig.ACCOUNTS_URL
) {
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request().newBuilder()
        if (token.isNotEmpty()) request.header("Authorization", "Bearer " + token)
        chain.proceed(request.build())
    }.followRedirects(false).build()

    private fun retrofit(url: String) = Retrofit.Builder().baseUrl(url).client(client)
        .addConverterFactory(GsonConverterFactory.create()).build()

    val accounts: AccountsApi = retrofit(accountsUrl).create(AccountsApi::class.java)
    val field: FieldApi = retrofit(fieldUrl).create(FieldApi::class.java)
}
