package be.lumen.tv.data.net

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Accès réseau des dépôts (Pexels, Immich, WebDAV, widgets) : OkHttp en production, faux réseau dans les tests. */
@Module
@InstallIn(SingletonComponent::class)
abstract class NetModule {
    @Binds
    @Singleton
    abstract fun httpClient(impl: OkHttpTransport): HttpClient
}
