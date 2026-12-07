package dev.jagoba.skinholder.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.jagoba.skinholder.core.AuthSessionManager
import dev.jagoba.skinholder.dataservice.api.BuffPriceApi
import dev.jagoba.skinholder.dataservice.api.CSFloatApi
import dev.jagoba.skinholder.dataservice.api.ItemsApiService
import dev.jagoba.skinholder.dataservice.api.LogApiService
import dev.jagoba.skinholder.dataservice.api.RegistroApiService
import dev.jagoba.skinholder.dataservice.api.StatsApiService
import dev.jagoba.skinholder.dataservice.api.SteamPriceApi
import dev.jagoba.skinholder.dataservice.api.UserItemApiService
import dev.jagoba.skinholder.dataservice.api.UserSettingsApiService
import dev.jagoba.skinholder.dataservice.repository.DashboardRepository
import dev.jagoba.skinholder.dataservice.repository.ExternalRepository
import dev.jagoba.skinholder.dataservice.repository.ItemsRepository
import dev.jagoba.skinholder.dataservice.repository.LogRepository
import dev.jagoba.skinholder.dataservice.repository.RegistroRepository
import dev.jagoba.skinholder.dataservice.repository.UserItemRepository
import dev.jagoba.skinholder.dataservice.repository.UserSettingsRepository
import dev.jagoba.skinholder.logic.LoggerService
import dev.jagoba.skinholder.logic.SteamPriceLogic
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideSteamPriceLogic(steamPriceApi: SteamPriceApi): SteamPriceLogic =
        SteamPriceLogic(steamPriceApi::fetchPrice)

    @Provides
    @Singleton
    fun provideItemsRepository(api: ItemsApiService, authSessionManager: AuthSessionManager): ItemsRepository =
        ItemsRepository(api, authSessionManager::getSessionLifetime)

    @Provides
    @Singleton
    fun provideUserItemRepository(api: UserItemApiService): UserItemRepository = UserItemRepository(api)

    @Provides
    @Singleton
    fun provideRegistroRepository(api: RegistroApiService): RegistroRepository = RegistroRepository(api)

    @Provides
    @Singleton
    fun provideExternalRepository(csFloatApi: CSFloatApi, buffPriceApi: BuffPriceApi): ExternalRepository =
        ExternalRepository(csFloatApi, buffPriceApi)

    @Provides
    @Singleton
    fun provideLogRepository(api: LogApiService): LogRepository = LogRepository(api)

    @Provides
    @Singleton
    fun provideLoggerService(logRepository: LogRepository): LoggerService = LoggerService(logRepository)

    @Provides
    @Singleton
    fun provideUserSettingsRepository(api: UserSettingsApiService): UserSettingsRepository = UserSettingsRepository(api)

    @Provides
    @Singleton
    fun provideDashboardRepository(
        registroRepository: RegistroRepository,
        statsApiService: StatsApiService,
        authSessionManager: AuthSessionManager,
    ): DashboardRepository = DashboardRepository(registroRepository, statsApiService, authSessionManager)
}
