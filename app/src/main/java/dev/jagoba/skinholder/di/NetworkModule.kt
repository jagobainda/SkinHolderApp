package dev.jagoba.skinholder.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.jagoba.skinholder.BuildConfig
import dev.jagoba.skinholder.core.AuthInterceptor
import dev.jagoba.skinholder.core.AuthSessionManager
import dev.jagoba.skinholder.core.SessionExpiredNotifier
import dev.jagoba.skinholder.core.SessionRefreshCoordinator
import dev.jagoba.skinholder.core.TokenAuthenticator
import dev.jagoba.skinholder.core.TokenRefresher
import dev.jagoba.skinholder.dataservice.api.AuthApi
import dev.jagoba.skinholder.dataservice.api.ExternalApiService
import dev.jagoba.skinholder.dataservice.api.ItemPrecioApiService
import dev.jagoba.skinholder.dataservice.api.ItemsApiService
import dev.jagoba.skinholder.dataservice.api.LogApiService
import dev.jagoba.skinholder.dataservice.api.RegistroApiService
import dev.jagoba.skinholder.dataservice.api.StatsApiService
import dev.jagoba.skinholder.dataservice.api.UserItemApiService
import dev.jagoba.skinholder.dataservice.api.UserSettingsApiService
import dev.jagoba.skinholder.dataservice.repository.AuthRepository
import javax.inject.Qualifier
import javax.inject.Singleton
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class Unauthenticated

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val BASE_URL = "https://shapi.jagoba.dev/"

    private fun createLoggingInterceptor(): HttpLoggingInterceptor = HttpLoggingInterceptor().apply {
        redactHeader(AuthInterceptor.HEADER_AUTHORIZATION)
        level = if (BuildConfig.DEBUG) {
            HttpLoggingInterceptor.Level.BASIC
        } else {
            HttpLoggingInterceptor.Level.NONE
        }
    }

    @Provides
    @Singleton
    @Unauthenticated
    fun provideUnauthenticatedOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(createLoggingInterceptor())
        .build()

    @Provides
    @Singleton
    @Unauthenticated
    fun provideUnauthenticatedRetrofit(@Unauthenticated okHttpClient: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    @Provides
    @Singleton
    @Unauthenticated
    fun provideUnauthenticatedAuthApi(@Unauthenticated retrofit: Retrofit): AuthApi =
        retrofit.create(AuthApi::class.java)

    @Provides
    @Singleton
    fun provideSessionRefreshCoordinator(
        authSessionManager: AuthSessionManager,
        authRepository: AuthRepository,
        sessionExpiredNotifier: SessionExpiredNotifier,
    ): SessionRefreshCoordinator = SessionRefreshCoordinator(
        tokenStore = authSessionManager,
        tokenRefresher = TokenRefresher(authRepository::refresh),
        sessionExpiredNotifier = sessionExpiredNotifier,
    )

    @Provides
    @Singleton
    fun provideTokenAuthenticator(
        authSessionManager: AuthSessionManager,
        authRepository: AuthRepository,
        sessionExpiredNotifier: SessionExpiredNotifier,
        sessionRefreshCoordinator: SessionRefreshCoordinator,
    ): TokenAuthenticator = TokenAuthenticator(
        tokenStore = authSessionManager,
        tokenRefresher = TokenRefresher(authRepository::refresh),
        sessionExpiredNotifier = sessionExpiredNotifier,
        refreshMutex = sessionRefreshCoordinator.refreshMutex,
    )

    @Provides
    @Singleton
    fun provideAuthInterceptor(authSessionManager: AuthSessionManager): AuthInterceptor =
        AuthInterceptor(authSessionManager)

    @Provides
    @Singleton
    fun provideOkHttpClient(authInterceptor: AuthInterceptor, tokenAuthenticator: TokenAuthenticator): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .authenticator(tokenAuthenticator)
            .addInterceptor(createLoggingInterceptor())
            .build()

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    @Provides
    @Singleton
    fun provideItemsApiService(retrofit: Retrofit): ItemsApiService = retrofit.create(ItemsApiService::class.java)

    @Provides
    @Singleton
    fun provideUserItemApiService(retrofit: Retrofit): UserItemApiService =
        retrofit.create(UserItemApiService::class.java)

    @Provides
    @Singleton
    fun provideItemPrecioApiService(retrofit: Retrofit): ItemPrecioApiService =
        retrofit.create(ItemPrecioApiService::class.java)

    @Provides
    @Singleton
    fun provideRegistroApiService(retrofit: Retrofit): RegistroApiService =
        retrofit.create(RegistroApiService::class.java)

    @Provides
    @Singleton
    fun provideStatsApiService(retrofit: Retrofit): StatsApiService = retrofit.create(StatsApiService::class.java)

    @Provides
    @Singleton
    fun provideLogApiService(retrofit: Retrofit): LogApiService = retrofit.create(LogApiService::class.java)

    @Provides
    @Singleton
    fun provideExternalApiService(retrofit: Retrofit): ExternalApiService =
        retrofit.create(ExternalApiService::class.java)

    @Provides
    @Singleton
    fun provideUserSettingsApiService(retrofit: Retrofit): UserSettingsApiService =
        retrofit.create(UserSettingsApiService::class.java)
}
