/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.types

import android.os.Parcelable
import com.sudoplatform.sudotelephony.internal.util.toRedactedString
import kotlinx.parcelize.Parcelize
import java.util.Date

/**
 * A number the user has blocked.
 *
 * A block covers all inbound communication from the number to the phone numbers the block
 * covers. Sending is not affected.
 *
 * The blocked number is sealed with the user's symmetric key and unsealed by the SDK, so
 * reading it requires a device that holds that key.
 *
 * @property id [String] ID of the block. The same number blocked in the same scope always has
 *  the same ID.
 * @property owner [String] ID of the user who blocked the number.
 * @property owners [List] Owners of the phone number for a block of one phone number. Empty
 *  for a block of every phone number of the user.
 * @property phoneNumberId [String] ID of the phone number the block applies to. `null` when
 *  the block covers every phone number of the user, including numbers provisioned later.
 * @property phoneNumber [String] The blocked number, as it was given to block.
 * @property version [Int] Version of this object, incremented on each update.
 * @property createdAt [Date] When the block was created.
 * @property updatedAt [Date] When the block was last updated.
 */
@Parcelize
data class BlockedPhoneNumber(
    val id: String,
    val owner: String,
    val owners: List<Owner>,
    val phoneNumberId: String? = null,
    val phoneNumber: String,
    val version: Int,
    val createdAt: Date,
    val updatedAt: Date,
) : Parcelable {
    /**
     * ID of the Sudo that owns the phone number the block applies to, or `null` for a block
     * of every phone number of the user or when the phone number belongs only to the user.
     */
    val sudoId: String?
        get() = owners.sudoId()

    /** Describes the block with [phoneNumber] redacted, so it can be logged. */
    override fun toString(): String = toRedactedString(::phoneNumber.name)
}

/**
 * A blocked phone number whose blocked number could not be unsealed.
 *
 * It carries every field of [BlockedPhoneNumber] except the sealed `phoneNumber`, so the block
 * can still be shown and unblocked by its [id].
 *
 * @property id [String] ID of the block. The same number blocked in the same scope always has
 *  the same ID.
 * @property owner [String] ID of the user who blocked the number.
 * @property owners [List] Owners of the phone number for a block of one phone number. Empty
 *  for a block of every phone number of the user.
 * @property phoneNumberId [String] ID of the phone number the block applies to. `null` when
 *  the block covers every phone number of the user, including numbers provisioned later.
 * @property version [Int] Version of this object, incremented on each update.
 * @property createdAt [Date] When the block was created.
 * @property updatedAt [Date] When the block was last updated.
 */
@Parcelize
data class PartialBlockedPhoneNumber(
    val id: String,
    val owner: String,
    val owners: List<Owner>,
    val phoneNumberId: String? = null,
    val version: Int,
    val createdAt: Date,
    val updatedAt: Date,
) : Parcelable {
    /**
     * ID of the Sudo that owns the phone number the block applies to, or `null` for a block
     * of every phone number of the user or when the phone number belongs only to the user.
     */
    val sudoId: String?
        get() = owners.sudoId()
}
