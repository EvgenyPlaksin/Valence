package com.lnight.valence.features.settings.impl.domain

import com.lnight.valence.core.model.OwnInviteResult
import com.lnight.valence.core.model.repository.OwnInviteRepository
import javax.inject.Inject

class GetOwnInviteUseCase
    @Inject
    constructor(
        private val ownInviteRepository: OwnInviteRepository,
    ) {
        suspend operator fun invoke(nickname: String?): OwnInviteResult = ownInviteRepository.getOwnInvite(nickname)
    }
