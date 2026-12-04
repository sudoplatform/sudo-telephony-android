/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber

import com.sudoplatform.sudotelephony.internal.domain.entities.common.PartialResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.SealedAttributeEntity

/**
 * The outcome of unsealing a page of blocked phone numbers.
 *
 * @property unsealed [List] The blocked phone numbers that were unsealed, in the order given.
 * @property failed [List] The blocked phone numbers that could not be unsealed, in the order
 *  given, each with a
 *  [com.sudoplatform.sudotelephony.SudoTelephonyClient.BlockedPhoneNumberException.UnsealingFailedException]
 *  as its cause.
 */
internal data class UnsealedBlockedPhoneNumbers(
    val unsealed: List<BlockedPhoneNumberEntity>,
    val failed: List<PartialResultEntity<PartialBlockedPhoneNumberEntity>>,
)

/**
 * Domain port that seals numbers before they are blocked and makes listed blocked numbers
 * readable.
 */
internal interface BlockedPhoneNumberSealer {
    /**
     * Seal numbers so they can be stored with their blocks and read back by [unseal].
     *
     * @param phoneNumbers [List] The numbers to seal.
     * @return The sealed numbers, in input order.
     * @throws com.sudoplatform.sudotelephony.keys.DeviceKeyManager.DeviceKeyManagerException
     *  if the user's symmetric key could not be created or used.
     */
    fun seal(phoneNumbers: List<String>): List<SealedAttributeEntity>

    /**
     * Unseal blocked phone numbers.
     *
     * An item that cannot be unsealed is returned in [UnsealedBlockedPhoneNumbers.failed]
     * rather than failing the whole call.
     *
     * @param sealed [List] The sealed blocked phone numbers.
     * @return The [UnsealedBlockedPhoneNumbers], split into those unsealed and those that
     *  failed.
     */
    fun unseal(sealed: List<SealedBlockedPhoneNumberEntity>): UnsealedBlockedPhoneNumbers
}
