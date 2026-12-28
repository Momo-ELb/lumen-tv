package be.lumen.tv.support

import be.lumen.tv.data.net.HttpClient
import be.lumen.tv.data.net.NetModule
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton

/** Tests Hilt : aucun accès à Internet, toutes les requêtes passent par le faux réseau de [FakeGallery]. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [NetModule::class])
object FakeNetModule {
    @Provides
    @Singleton
    fun httpClient(): HttpClient = FakeGallery.http()
}
