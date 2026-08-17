package com.example.freemusic.di

import android.content.Context
import com.example.freemusic.BuildConfig
import com.example.freemusic.data.remote.AudiusApi
import com.squareup.moshi.Moshi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    private const val CACHE_SIZE_BYTES = 20L * 1024 * 1024
    private const val TIMEOUT_SECONDS = 20L

    @Provides
    @Singleton
    fun provideMoshi(): Moshi = Moshi.Builder().build()

    @Provides
    @Singleton
    fun provideOkHttpClient(@ApplicationContext context: Context): OkHttpClient {
        val builder =
            OkHttpClient
                .Builder()
                .cache(Cache(context.cacheDir.resolve("http"), CACHE_SIZE_BYTES))
                .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .addInterceptor(apiKeyInterceptor())

        if (BuildConfig.DEBUG) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC },
            )
        }
        return builder.build()
    }

    /** 有 api_key 时带上以提高限额；没有也能读公开曲目。 */
    private fun apiKeyInterceptor() = Interceptor { chain ->
        val key = BuildConfig.AUDIUS_API_KEY
        if (key.isBlank()) return@Interceptor chain.proceed(chain.request())
        val url =
            chain.request().url.newBuilder()
                .addQueryParameter("api_key", key)
                .build()
        chain.proceed(chain.request().newBuilder().url(url).build())
    }

    @Provides
    @Singleton
    fun provideAudiusApi(client: OkHttpClient, moshi: Moshi): AudiusApi = Retrofit
        .Builder()
        .baseUrl(AudiusApi.BASE_URL)
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(AudiusApi::class.java)
}
