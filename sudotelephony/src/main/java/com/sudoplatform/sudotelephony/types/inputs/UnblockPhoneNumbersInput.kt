/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.types.inputs

/**
 * Input object containing the properties used to remove blocks with
 * [com.sudoplatform.sudotelephony.SudoTelephonyClient.unblockPhoneNumbers].
 *
 * @property ids [List] Identifiers of the blocks to remove, as
 *  [com.sudoplatform.sudotelephony.types.BlockedPhoneNumber.id] returned by
 *  [com.sudoplatform.sudotelephony.SudoTelephonyClient.listBlockedPhoneNumbers].
 */
data class UnblockPhoneNumbersInput(
    val ids: List<String>,
)
