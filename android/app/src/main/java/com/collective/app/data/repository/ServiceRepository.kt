package com.collective.app.data.repository

import android.util.Log
import com.collective.app.data.model.Service
import com.collective.app.data.remote.Collections
import com.collective.app.data.remote.awaitOrQueue
import com.collective.app.data.remote.createdAtMillis
import com.collective.app.data.remote.dto.CreateServiceRequest
import com.collective.app.data.remote.fields
import com.collective.app.data.remote.serviceFrom
import com.collective.app.data.remote.toUserMessage
import com.collective.app.util.NetworkMonitor
import com.collective.app.util.Resource
import com.collective.app.util.SearchTokens
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Custom feature: Categorized search/filtering. Both run as Firestore
 * queries: the category is an equality filter, and a text search is an
 * `array-contains` on each service's searchTokens (see util/SearchTokens.kt),
 * so results come from the whole collection, not just what's been loaded.
 *
 * Offline Mode comes from Firestore's persistence: with no connection these
 * reads are answered from the on-device copy of everything viewed before.
 */
@Singleton
class ServiceRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val userRepository: UserRepository,
    private val networkMonitor: NetworkMonitor,
) {
    private val services get() = firestore.collection(Collections.SERVICES)

    suspend fun refreshServices(category: String?, search: String?): Resource<List<Service>> = try {
        val categoryFilter = category?.takeIf { it != SearchTokens.ALL }
        val term = search?.trim().orEmpty()
        val token = SearchTokens.queryToken(categoryFilter, term)

        val query: Query = when {
            token != null -> services.whereArrayContains("searchTokens", token)
            categoryFilter != null -> services.whereEqualTo("category", categoryFilter)
            else -> services
        }
        val newestFirst = withProviders(
            query.limit(MAX_RESULTS).get().await().documents
                .map { it.createdAtMillis() to serviceFrom(it.id, it.fields()) }
                .sortedByDescending { it.first }
                .map { it.second }
        )
        val list = if (token == null) {
            newestFirst
        } else {
            newestFirst
                // Firestore matched the longest word; a multi-word search
                // also needs the rest of its words in each result...
                .filter { SearchTokens.matches(term, it.title, it.description, it.category, it.providerName.orEmpty()) }
                // ...and the best matches come first (the sort is stable, so ties stay newest-first).
                .sortedByDescending { SearchTokens.relevance(term, it.title, it.providerName.orEmpty()) }
        }
        Log.d(TAG, "Loaded ${list.size} service(s) (category=${category ?: "all"}, query token=${token ?: "none"})")
        Resource.Success(list)
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to load services"))
    }

    suspend fun getServiceById(id: String): Resource<Service> = try {
        val snapshot = services.document(id).get().await()
        if (snapshot.exists()) Resource.Success(withProviders(listOf(serviceFrom(snapshot.id, snapshot.fields()))).first())
        else Resource.Error("Service not found")
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to load service"))
    }

    /** How many services [userId] has listed - for the profile stats. */
    suspend fun countByOwner(userId: String): Int = try {
        services.whereEqualTo("userId", userId).limit(MAX_RESULTS).get().await().size()
    } catch (e: Exception) {
        0
    }

    /** Works offline: the listing is visible at once and uploads when connectivity returns. */
    suspend fun createService(request: CreateServiceRequest): Resource<Service> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        if (request.title.isBlank()) return Resource.Error("Give the service a title")
        if (request.price < 0) return Resource.Error("Price can't be negative")
        return try {
            // The provider's name is indexed too, so students can be found by name.
            val providerName = (userRepository.getUser(me) as? Resource.Success)?.data?.fullName.orEmpty()
            val ref = services.document()
            val data = mapOf(
                "serviceId" to ref.id,
                "userId" to me,
                "title" to request.title.trim(),
                "description" to request.description.trim(),
                "category" to request.category,
                "price" to request.price,
                "availability" to request.availability.trim(),
                "searchTokens" to SearchTokens.forService(request.title, request.description, request.category, providerName),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.set(data).awaitOrQueue(networkMonitor)
            Log.i(TAG, "Service ${ref.id} created (category=${request.category})")
            Resource.Success(serviceFrom(ref.id, data))
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to create service"))
        }
    }

    /** The owner edits their listing. The search index is rebuilt so the new title and description are searchable. */
    suspend fun updateService(serviceId: String, request: CreateServiceRequest): Resource<Service> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        if (request.title.isBlank()) return Resource.Error("Give the service a title")
        if (request.price < 0) return Resource.Error("Price can't be negative")
        return try {
            val providerName = (userRepository.getUser(me) as? Resource.Success)?.data?.fullName.orEmpty()
            val changes = mapOf(
                "title" to request.title.trim(),
                "description" to request.description.trim(),
                "category" to request.category,
                "price" to request.price,
                "availability" to request.availability.trim(),
                "searchTokens" to SearchTokens.forService(request.title, request.description, request.category, providerName),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            services.document(serviceId).update(changes).awaitOrQueue(networkMonitor)
            Log.i(TAG, "Service $serviceId updated by its owner")
            Resource.Success(serviceFrom(serviceId, changes + mapOf("serviceId" to serviceId, "userId" to me)))
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to update service"))
        }
    }

    suspend fun deleteService(id: String): Resource<Unit> = try {
        services.document(id).delete().awaitOrQueue(networkMonitor)
        Log.i(TAG, "Service $id deleted by its owner")
        Resource.Success(Unit)
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to delete service"))
    }

    /** Fills in each card's provider name and rating - one profile read per distinct provider. */
    private suspend fun withProviders(list: List<Service>): List<Service> {
        val providers = userRepository.usersById(list.map { it.userId })
        return list.map { service ->
            val provider = providers[service.userId] ?: return@map service
            service.copy(
                providerName = provider.fullName.takeIf { it.isNotBlank() },
                providerRating = provider.rating,
            )
        }
    }

    private companion object {
        const val TAG = "ServiceRepository"
        const val MAX_RESULTS = 100L
    }
}
