package be.lumen.tv.support

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore

/**
 * ViewModel créé à la main mais rangé dans [store] : `store.clear()` en fin de test appelle onCleared et annule
 * ses coroutines. Sans cela, une coroutine encore en vol après le test lève une exception que kotlinx-coroutines-test
 * reporte sur le test suivant.
 */
inline fun <reified T : ViewModel> ownedViewModel(store: ViewModelStore, crossinline create: () -> T): T =
    ViewModelProvider(
        store,
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <V : ViewModel> create(modelClass: Class<V>): V = create() as V
        },
    )[T::class.java]
