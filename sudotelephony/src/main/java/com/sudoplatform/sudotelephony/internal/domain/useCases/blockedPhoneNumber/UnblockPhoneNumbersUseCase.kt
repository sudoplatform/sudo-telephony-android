/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.domain.useCases.blockedPhoneNumber

import com.sudoplatform.sudologging.Logger
import com.sudoplatform.sudotelephony.internal.data.common.transformers.ErrorTransformer
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberBatchResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberService
import com.sudoplatform.sudotelephony.internal.domain.entities.configuration.ConfigurationDataService

/**
 * Application business logic for removing a batch of the user's blocks. The IDs are sent in
 * requests of at most the configured unblock limit, one after another.
 *
 * @property blockedPhoneNumberService [BlockedPhoneNumberService] The domain port used to
 *  unblock.
 * @property configurationDataService [ConfigurationDataService] Supplies the unblock limit.
 * @property logger [Logger] The SDK logger.
 */
internal class UnblockPhoneNumbersUseCase(
    private val blockedPhoneNumberService: BlockedPhoneNumberService,
    private val configurationDataService: ConfigurationDataService,
    private val logger: Logger,
) {
    /**
     * Remove the blocks.
     *
     * If a later request fails, the error is thrown and the earlier requests stay applied.
     *
     * @param ids [List] IDs of the blocks to remove.
     * @return A [BlockedPhoneNumberBatchResultEntity] with the removed and not removed blocks
     *  of every request, in request order.
     * @throws com.sudoplatform.sudotelephony.SudoTelephonyClient.BlockedPhoneNumberException
     *  for any failure.
     */
    suspend fun execute(ids: List<String>): BlockedPhoneNumberBatchResultEntity {
        logger.debug("${this::class.java.simpleName} count: ${ids.size}")
        if (ids.isEmpty()) {
            return BlockedPhoneNumberBatchResultEntity(succeededIds = emptyList(), failedIds = emptyList())
        }

        try {
            val limit = configurationDataService.getConfigurationData().unblockPhoneNumbersLimit
            val succeededIds = mutableListOf<String>()
            val failedIds = mutableListOf<String>()
            for (chunk in ids.chunked(limit)) {
                val batch = blockedPhoneNumberService.unblock(chunk)
                succeededIds.addAll(batch.succeededIds)
                failedIds.addAll(batch.failedIds)
            }
            return BlockedPhoneNumberBatchResultEntity(succeededIds = succeededIds, failedIds = failedIds)
        } catch (e: Throwable) {
            logger.error("unexpected error $e")
            throw ErrorTransformer.interpretBlockedPhoneNumberException(e)
        }
    }
}
