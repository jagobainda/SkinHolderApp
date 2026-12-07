package dev.jagoba.skinholder.dataservice.repository

import dev.jagoba.skinholder.core.SessionExpiredException
import dev.jagoba.skinholder.dataservice.api.ItemsApiService
import dev.jagoba.skinholder.models.items.Item
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ItemsRepository(private val api: ItemsApiService, private val getSessionLifetime: () -> Job?) {

    private data class Catalog(val session: Job, val items: Deferred<List<Item>>)

    private val mutex = Mutex()
    private val catalog = AtomicReference<Catalog?>()

    suspend fun getItems(): Result<List<Item>> = requestResult {
        val session = getSessionLifetime() ?: throw SessionExpiredException()
        val entry = mutex.withLock {
            if (!session.isActive) throw SessionExpiredException()
            catalog.get()?.takeIf { it.session === session && !it.items.isCancelled } ?: loadCatalog(session)
        }
        entry.items.await()
    }

    private fun loadCatalog(session: Job): Catalog {
        val items = CoroutineScope(session).async(Dispatchers.Default, start = CoroutineStart.LAZY) {
            api.getItems().sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.marketHashName })
        }
        val entry = Catalog(session, items)
        catalog.set(entry)
        items.invokeOnCompletion { error ->
            if (error == null) {
                session.invokeOnCompletion { catalog.compareAndSet(entry, null) }
            } else {
                catalog.compareAndSet(entry, null)
            }
        }
        return entry
    }
}
