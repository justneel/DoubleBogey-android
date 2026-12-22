package com.maphack.doublebogey.phone.data.flags

import com.maphack.doublebogey.shared.flags.FlagConfig
import kotlinx.coroutines.flow.Flow

/** The feature flag rules from the server, kept on the phone, and the ID of this install that rollouts are decided by. */
interface FlagConfigRepository {
    /** The saved rules and the install ID. Before the server has been reached, the rules are empty, so every flag has its default. */
    val config: Flow<FlagConfig>

    /** Asks the server for the rules and saves them. Throws if the server can't be reached; the saved rules stay. */
    suspend fun refresh()
}
