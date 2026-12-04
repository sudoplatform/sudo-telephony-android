/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber

import com.sudoplatform.sudotelephony.internal.domain.entities.common.SealedAttributeEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.phoneNumber.OwnerEntity
import java.util.Date

/**
 * Core entity representation of a blocked phone number as returned by the service, with the
 * blocked number still sealed.
 *
 * @property id [String] ID of the block.
 * @property owner [String] ID of the user who blocked the number.
 * @property owners [List] Owners of the phone number a block of one phone number applies to.
 *  Empty for a block of every phone number of the user.
 * @property phoneNumberId [String] ID of the phone number the block applies to. `null` when
 *  it applies to every phone number of the user.
 * @property sealedValue [SealedAttributeEntity] The blocked number, as sealed by the client
 *  when it blocked it.
 * @property version [Int] Version of this entity. Increments on update.
 * @property createdAt [Date] When the block was created.
 * @property updatedAt [Date] When the block was last updated.
 */
internal data class SealedBlockedPhoneNumberEntity(
    val id: String,
    val owner: String,
    val owners: List<OwnerEntity>,
    val phoneNumberId: String? = null,
    val sealedValue: SealedAttributeEntity,
    val version: Int,
    val createdAt: Date,
    val updatedAt: Date,
)

/**
 * Core entity representation of a blocked phone number, with the blocked number made
 * readable.
 *
 * @property id [String] ID of the block.
 * @property owner [String] ID of the user who blocked the number.
 * @property owners [List] Owners of the phone number a block of one phone number applies to.
 *  Empty for a block of every phone number of the user.
 * @property phoneNumberId [String] ID of the phone number the block applies to. `null` when
 *  it applies to every phone number of the user.
 * @property phoneNumber [String] The blocked number.
 * @property version [Int] Version of this entity. Increments on update.
 * @property createdAt [Date] When the block was created.
 * @property updatedAt [Date] When the block was last updated.
 */
internal data class BlockedPhoneNumberEntity(
    val id: String,
    val owner: String,
    val owners: List<OwnerEntity>,
    val phoneNumberId: String? = null,
    val phoneNumber: String,
    val version: Int,
    val createdAt: Date,
    val updatedAt: Date,
)

/**
 * Core entity representation of the fields of a blocked phone number that are never sealed,
 * used when the blocked number could not be unsealed.
 *
 * @property id [String] ID of the block.
 * @property owner [String] ID of the user who blocked the number.
 * @property owners [List] Owners of the phone number a block of one phone number applies to.
 *  Empty for a block of every phone number of the user.
 * @property phoneNumberId [String] ID of the phone number the block applies to. `null` when
 *  it applies to every phone number of the user.
 * @property version [Int] Version of this entity. Increments on update.
 * @property createdAt [Date] When the block was created.
 * @property updatedAt [Date] When the block was last updated.
 */
internal data class PartialBlockedPhoneNumberEntity(
    val id: String,
    val owner: String,
    val owners: List<OwnerEntity>,
    val phoneNumberId: String? = null,
    val version: Int,
    val createdAt: Date,
    val updatedAt: Date,
)

/**
 * Core entity representation of the outcome of a block or unblock request.
 *
 * @property succeededIds [List] IDs of the blocks the operation applied to.
 * @property failedIds [List] IDs of the blocks the operation did not apply to.
 */
internal data class BlockedPhoneNumberBatchResultEntity(
    val succeededIds: List<String>,
    val failedIds: List<String>,
)
