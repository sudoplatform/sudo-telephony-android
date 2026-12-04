/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.domain.useCases.blockedPhoneNumber

import com.sudoplatform.sudologging.Logger
import com.sudoplatform.sudotelephony.internal.data.common.transformers.ErrorTransformer
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockPhoneNumberRequestItem
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockPhoneNumbersRequest
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberBatchResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberSealer
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberService
import com.sudoplatform.sudotelephony.internal.domain.entities.configuration.ConfigurationDataService

/**
 * Input for [BlockPhoneNumbersUseCase].
 *
 * @property phoneNumbers [List] The numbers to block.
 * @property phoneNumberId [String] ID of the phone number to block the numbers for. `null` to
 *  block them for every phone number of the user.
 */
internal data class BlockPhoneNumbersUseCaseInput(
    val phoneNumbers: List<String>,
    val phoneNumberId: String? = null,
)

/**
 * Application business logic for blocking numbers. The numbers are sealed with the user's
 * symmetric key and sent in requests of at most the configured block limit, one after another.
 *
 * @property blockedPhoneNumberService [BlockedPhoneNumberService] The domain port used to block.
 * @property blockedPhoneNumberSealer [BlockedPhoneNumberSealer] Seals the numbers.
 * @property configurationDataService [ConfigurationDataService] Supplies the block limit.
 * @property logger [Logger] The SDK logger. Blocked numbers are never logged.
 */
internal class BlockPhoneNumbersUseCase(
    private val blockedPhoneNumberService: BlockedPhoneNumberService,
    private val blockedPhoneNumberSealer: BlockedPhoneNumberSealer,
    private val configurationDataService: ConfigurationDataService,
    private val logger: Logger,
) {
    /**
     * Block the numbers.
     *
     * If a later request fails, the error is thrown and the earlier requests stay applied.
     *
     * @param input [BlockPhoneNumbersUseCaseInput] The numbers to block and the scope of the
     *  block.
     * @return A [BlockedPhoneNumberBatchResultEntity] with the IDs of every request, in
     *  request order.
     * @throws com.sudoplatform.sudotelephony.SudoTelephonyClient.BlockedPhoneNumberException
     *  for any failure.
     */
    suspend fun execute(input: BlockPhoneNumbersUseCaseInput): BlockedPhoneNumberBatchResultEntity {
        logger.debug(
            "${this::class.java.simpleName} count: ${input.phoneNumbers.size} phoneNumberId: ${input.phoneNumberId}",
        )
        if (input.phoneNumbers.isEmpty()) {
            return BlockedPhoneNumberBatchResultEntity(succeededIds = emptyList(), failedIds = emptyList())
        }

        try {
            val limit = configurationDataService.getConfigurationData().blockPhoneNumbersLimit
            val sealedValues = blockedPhoneNumberSealer.seal(input.phoneNumbers)
            val items =
                input.phoneNumbers.mapIndexed { index, phoneNumber ->
                    BlockPhoneNumberRequestItem(phoneNumber = phoneNumber, sealedValue = sealedValues[index])
                }
            val succeededIds = mutableListOf<String>()
            val failedIds = mutableListOf<String>()
            for (chunk in items.chunked(limit)) {
                val batch =
                    blockedPhoneNumberService.block(
                        BlockPhoneNumbersRequest(phoneNumbers = chunk, phoneNumberId = input.phoneNumberId),
                    )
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
