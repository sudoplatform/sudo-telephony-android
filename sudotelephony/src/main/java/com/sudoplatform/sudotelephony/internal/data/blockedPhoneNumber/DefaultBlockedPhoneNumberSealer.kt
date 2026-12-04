/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.data.blockedPhoneNumber

import com.sudoplatform.sudologging.Logger
import com.sudoplatform.sudotelephony.SudoTelephonyClient.BlockedPhoneNumberException
import com.sudoplatform.sudotelephony.internal.data.blockedPhoneNumber.transformers.BlockedPhoneNumberTransformer
import com.sudoplatform.sudotelephony.internal.data.common.StringConstants
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberSealer
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.PartialBlockedPhoneNumberEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.SealedBlockedPhoneNumberEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.UnsealedBlockedPhoneNumbers
import com.sudoplatform.sudotelephony.internal.domain.entities.common.PartialResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.SealedAttributeEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.SymmetricSealingAlgorithmEntity
import com.sudoplatform.sudotelephony.keys.ServiceKeyManager

/**
 * Implementation of [BlockedPhoneNumberSealer] that seals and unseals blocked phone numbers
 * with the user's symmetric key. Sealing creates the key first if this device doesn't have
 * one.
 *
 * Each sealed value names the key that sealed it, so unsealing looks the key up by that ID
 * rather than through a phone number. New values are sealed with [sealingAlgorithm]; each
 * value is unsealed with the algorithm recorded on it, so values sealed with another supported
 * algorithm, on another device or before the setting changed, still unseal.
 *
 * @property serviceKeyManager [ServiceKeyManager] Holds the user's symmetric key.
 * @property sealingAlgorithm [SymmetricSealingAlgorithmEntity] The algorithm new values are
 *  sealed with.
 * @property logger [Logger] Errors and diagnostic information are logged here. Blocked
 *  numbers are never logged.
 */
internal class DefaultBlockedPhoneNumberSealer(
    private val serviceKeyManager: ServiceKeyManager,
    private val sealingAlgorithm: SymmetricSealingAlgorithmEntity,
    private val logger: Logger,
) : BlockedPhoneNumberSealer {
    override fun seal(phoneNumbers: List<String>): List<SealedAttributeEntity> {
        if (phoneNumbers.isEmpty()) {
            return emptyList()
        }

        // Resolved once so that every number of the call is sealed with the same key.
        val keyId = serviceKeyManager.getOrCreateSymmetricKey().keyId
        return phoneNumbers.map { phoneNumber ->
            SealedAttributeEntity(
                algorithm = sealingAlgorithm.algorithmName,
                keyId = keyId,
                plainTextType = PLAIN_TEXT_TYPE_STRING,
                base64EncodedSealedData =
                    serviceKeyManager.sealStringWithSymmetricKeyId(keyId, phoneNumber, sealingAlgorithm),
            )
        }
    }

    override fun unseal(sealed: List<SealedBlockedPhoneNumberEntity>): UnsealedBlockedPhoneNumbers {
        val unsealed = mutableListOf<BlockedPhoneNumberEntity>()
        val failed = mutableListOf<PartialResultEntity<PartialBlockedPhoneNumberEntity>>()
        for (blockedPhoneNumber in sealed) {
            try {
                unsealed.add(unsealOne(blockedPhoneNumber))
            } catch (e: Exception) {
                logger.error("failed to unseal blocked phone number ${blockedPhoneNumber.id}: $e")
                failed.add(
                    PartialResultEntity(
                        BlockedPhoneNumberTransformer.fromSealedToPartialEntity(blockedPhoneNumber),
                        BlockedPhoneNumberException.UnsealingFailedException(
                            "Could not unseal blocked phone number ${blockedPhoneNumber.id}",
                            e,
                        ),
                    ),
                )
            }
        }
        return UnsealedBlockedPhoneNumbers(unsealed = unsealed, failed = failed)
    }

    private fun unsealOne(sealed: SealedBlockedPhoneNumberEntity): BlockedPhoneNumberEntity {
        val sealedValue = sealed.sealedValue
        val algorithm =
            SymmetricSealingAlgorithmEntity.fromAlgorithmName(sealedValue.algorithm)
                ?: throw BlockedPhoneNumberException.FailedException(
                    "${StringConstants.UNSUPPORTED_SEALING_ALGORITHM_MSG} ${sealedValue.algorithm}",
                )
        if (!serviceKeyManager.symmetricKeyExists(sealedValue.keyId)) {
            throw BlockedPhoneNumberException.KeyNotFoundException(
                StringConstants.BLOCKED_PHONE_NUMBER_KEY_NOT_FOUND_MSG,
            )
        }
        val phoneNumber =
            serviceKeyManager.unsealStringWithSymmetricKeyId(
                sealedValue.keyId,
                sealedValue.base64EncodedSealedData,
                algorithm,
            )
        return BlockedPhoneNumberTransformer.fromSealedToEntity(sealed, phoneNumber)
    }

    private companion object {
        /** Data type recorded on every sealed blocked number. */
        const val PLAIN_TEXT_TYPE_STRING = "string"
    }
}
