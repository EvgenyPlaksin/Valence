package com.lnight.valence.core.model.repository

import com.lnight.valence.core.model.OwnInviteResult

interface OwnInviteRepository {
    suspend fun getOwnInvite(nickname: String?): OwnInviteResult
}
