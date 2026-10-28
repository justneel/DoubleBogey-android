package com.maphack.doublebogey.wear.data.weather

import com.maphack.doublebogey.shared.weather.Wind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** The wind over the course, kept in memory only. */
@Singleton
class InMemoryWindRepository @Inject constructor() : WindRepository {
    private val state = MutableStateFlow<Wind?>(null)
    override val wind: Flow<Wind?> = state.asStateFlow()

    override suspend fun save(wind: Wind?) {
        state.value = wind
    }
}
