package com.neteinstein.donaclone.core.network.di

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.neteinstein.donaclone.core.network.api.DomotalkApi
import com.neteinstein.donaclone.core.network.api.DomotalkApiImpl
import com.neteinstein.donaclone.core.network.api.ReleasesApi
import com.neteinstein.donaclone.core.network.api.WeatherApi
import com.neteinstein.donaclone.core.network.connectivity.ConnectivityObserver
import com.neteinstein.donaclone.core.network.discovery.DiscoveryClient
import com.neteinstein.donaclone.core.network.discovery.UdpDiscoveryClient
import com.neteinstein.donaclone.core.network.donaJson
import com.neteinstein.donaclone.core.network.logging.donaHttpLoggingInterceptor
import com.neteinstein.donaclone.core.network.socket.DomotalkSocket
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.koin.core.qualifier.named
import org.koin.dsl.module
import retrofit2.Retrofit

// The app's release site - see website/ and ReleasesApi.
private const val RELEASES_BASE_URL = "https://dona.pedrovicente.pt/"
private const val RELEASES_QUALIFIER = "releases"

val networkModule =
    module {
        single { donaJson() }
        single<OkHttpClient> {
            DomotalkSocket
                .defaultOkHttpClient()
                .newBuilder()
                .addInterceptor(donaHttpLoggingInterceptor())
                .build()
        }
        single { DomotalkSocket(okHttpClient = get(), json = get()) }
        single<DomotalkApi> { DomotalkApiImpl(socket = get(), json = get()) }
        single<DiscoveryClient> { UdpDiscoveryClient() }
        single { ConnectivityObserver(get()) }

        // Plain, standard-TLS client for the public internet (the release site and the weather
        // service) - deliberately separate from the trust-all client above, which exists only to
        // reach the local hub's commonly self-signed certificate and must never be reused for a
        // real internet endpoint.
        single<OkHttpClient>(named(RELEASES_QUALIFIER)) {
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request =
                        chain
                            .request()
                            .newBuilder()
                            .header("Accept", "application/json")
                            .header("User-Agent", "DonaClone-Android")
                            .build()
                    chain.proceed(request)
                }.addInterceptor(donaHttpLoggingInterceptor())
                .build()
        }
        single<ReleasesApi> {
            Retrofit
                .Builder()
                .baseUrl(RELEASES_BASE_URL)
                .client(get(named(RELEASES_QUALIFIER)))
                .addConverterFactory(get<Json>().asConverterFactory("application/json".toMediaType()))
                .build()
                .create(ReleasesApi::class.java)
        }
        single<WeatherApi> {
            Retrofit
                .Builder()
                .baseUrl(WeatherApi.BASE_URL)
                .client(get(named(RELEASES_QUALIFIER)))
                .addConverterFactory(get<Json>().asConverterFactory("application/json".toMediaType()))
                .build()
                .create(WeatherApi::class.java)
        }
    }
