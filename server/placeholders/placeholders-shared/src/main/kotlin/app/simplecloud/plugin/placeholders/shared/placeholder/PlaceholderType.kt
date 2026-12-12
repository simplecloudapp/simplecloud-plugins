package app.simplecloud.plugin.placeholders.shared.placeholder

import app.simplecloud.api.CloudApi

interface PlaceholderType<T : Any> {

    val prefix: String

    val properties: Set<String>

    val propertyPrefixes: Set<String> get() = emptySet()

    fun isViewerScoped(): Boolean = false

    fun getValue(resource: T, property: String): Any?

    suspend fun loadCurrent(api: CloudApi): T?

    suspend fun load(api: CloudApi, target: String): T?
}
