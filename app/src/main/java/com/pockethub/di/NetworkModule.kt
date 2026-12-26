package com.pockethub.di

import android.content.Context
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.SvgDecoder
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.pockethub.BuildConfig
import com.pockethub.data.remote.AccountRepository
import com.pockethub.data.remote.AuthInterceptor
import com.pockethub.data.remote.GitHubApi
import com.pockethub.data.remote.TokenRefreshAuthenticator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import com.pockethub.data.remote.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        encodeDefaults = false
    }

    /**
     * DoH-backed resolver with system-DNS fallback.
     *
     * Mainland ISPs poison GitHub DNS records; resolving through an encrypted
     * public resolver (AliDNS — reachable in CN, no account) returns the real
     * IPs and sidesteps that. If DoH itself is unreachable we fall back to the
     * system resolver so the app never hard-fails because of this feature.
     *
     * The endpoint is user-configurable (Settings → DoH). The resolver is
     * built lazily on the FIRST DNS lookup — always an OkHttp worker thread —
     * so reading DataStore there never blocks the main thread (same intent as
     * upstream #32 commit 91f131c). Changing the provider takes effect on the
     * next app start: the OkHttpClient (and this resolver) are singletons.
     */
    @Provides
    @Singleton
    fun provideDns(settings: SettingsRepository): okhttp3.Dns {
        val bootstrapClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
        val resolver by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
            val url = runCatching { runBlocking { settings.dohUrl.first() } }
                .getOrDefault(SettingsRepository.DEFAULT_DOH_URL)
            okhttp3.dnsoverhttps.DnsOverHttps.Builder()
                .client(bootstrapClient)
                .url(url.toHttpUrl())
                .bootstrapDnsHosts(
                    java.net.InetAddress.getByName("223.5.5.5"),
                    java.net.InetAddress.getByName("223.6.6.6"),
                )
                .includeIPv6(false)
                .build()
        }
        return object : okhttp3.Dns {
            override fun lookup(hostname: String): List<java.net.InetAddress> =
                try {
                    resolver.lookup(hostname)
                } catch (_: Throwable) {
                    okhttp3.Dns.SYSTEM.lookup(hostname)
                }
        }
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        tokenRefreshAuthenticator: TokenRefreshAuthenticator,
        dns: okhttp3.Dns,
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            // Redirects stay manual: workflow logs rely on a 302 to a signed
            // blob URL. Same-origin GET/HEAD 301/302/307/308 (e.g. a renamed
            // repository) are followed by ApiRedirectInterceptor below.
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(ApiRedirectInterceptor())
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(authInterceptor)
            .authenticator(tokenRefreshAuthenticator)
            .dns(dns)

        if (BuildConfig.DEBUG) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.HEADERS
                }
            )
        }
        return builder.build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit {
        val contentType = "application/json; charset=utf-8".toMediaType()
        return Retrofit.Builder()
            .baseUrl(BuildConfig.GITHUB_API_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    fun provideGitHubApi(retrofit: Retrofit): GitHubApi {
        return retrofit.create(GitHubApi::class.java)
    }

    // No-auth client/Retrofit for PUBLIC read endpoints — mirrors the main
    // client minus the auth interceptor/authenticator. Used as the anonymous
    // retry when org policies 404 an OAuth-app token on org-related data
    // (see PublicEndpoints for the full rationale).
    @Provides
    @Singleton
    @javax.inject.Named("publicOkHttp")
    fun providePublicOkHttpClient(dns: okhttp3.Dns): OkHttpClient =
        OkHttpClient.Builder()
            // Raw GitHub content and release assets commonly respond with a
            // redirect. This client has no auth interceptor, so following it
            // is safe and avoids a second manual request in file viewers.
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .dns(dns)
            .build()

    @Provides
    @Singleton
    @javax.inject.Named("publicRetrofit")
    fun providePublicRetrofit(
        @javax.inject.Named("publicOkHttp") client: OkHttpClient,
        json: Json,
    ): Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.GITHUB_API_BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json; charset=utf-8".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun providePublicEndpoints(
        @javax.inject.Named("publicRetrofit") retrofit: Retrofit,
    ): com.pockethub.data.remote.PublicEndpoints = retrofit.create(com.pockethub.data.remote.PublicEndpoints::class.java)

    // Coil ImageLoader with SVG support so README badges / logos / charts (.svg) decode.
    // Explicit 3-tier caching: memory cache (hot images) → disk cache (survives
    // process death) → network. Crossfade smooths cache-miss loads.
    @Provides
    @Singleton
    fun provideImageLoader(
        @ApplicationContext context: Context,
        @javax.inject.Named("publicOkHttp") publicClient: OkHttpClient,
    ): ImageLoader = ImageLoader.Builder(context)
        .okHttpClient(imageHttpClient(publicClient))
        .components {
            add(SvgDecoder.Factory())
            add(GifDecoder.Factory())
        }
        .memoryCache {
            coil.memory.MemoryCache.Builder(context)
                .maxSizePercent(0.25)
                .build()
        }
        .diskCache {
            coil.disk.DiskCache.Builder()
                .directory(context.cacheDir.resolve("image_cache"))
                .maxSizeBytes(100L * 1024 * 1024) // 100 MB
                .build()
        }
        .crossfade(true)
        .build()
}
