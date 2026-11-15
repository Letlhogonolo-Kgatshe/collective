package com.collective.app.di

import com.collective.app.data.remote.OsrmService
import com.collective.app.data.remote.PhotonService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Named
import javax.inject.Singleton

/**
 * Retrofit clients for the two free REST APIs the app calls: Photon (address
 * search) and OSRM (road routes). Each host gets its own Retrofit instance.
 * Reference: https://square.github.io/retrofit/
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideRetrofit(): Retrofit {
        return Retrofit.Builder()
            .baseUrl("https://photon.komoot.io/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    fun providePhotonService(retrofit: Retrofit): PhotonService {
        return retrofit.create(PhotonService::class.java)
    }

    @Provides
    @Singleton
    @Named("osrm")
    fun provideOsrmRetrofit(): Retrofit {
        return Retrofit.Builder()
            .baseUrl("https://router.project-osrm.org/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    fun provideOsrmService(@Named("osrm") retrofit: Retrofit): OsrmService {
        return retrofit.create(OsrmService::class.java)
    }
}
