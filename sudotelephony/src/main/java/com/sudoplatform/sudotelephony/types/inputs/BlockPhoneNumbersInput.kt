/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.types.inputs

import com.sudoplatform.sudotelephony.types.PhoneNumberState

/**
 * Input object containing the properties used to block numbers with
 * [com.sudoplatform.sudotelephony.SudoTelephonyClient.blockPhoneNumbers].
 *
 * @property phoneNumbers [List] The numbers to block, each in E.164 format or a short code.
 *  The service ignores spaces, dashes, dots and parentheses.
 * @property phoneNumberId [String] Identifier of one of the caller's phone numbers in
 *  [PhoneNumberState.Provisioning], [PhoneNumberState.Active] or [PhoneNumberState.Suspended]
 *  to block the numbers for. `null` to block them for every phone number of the caller,
 *  including numbers provisioned later.
 */
data class BlockPhoneNumbersInput(
    val phoneNumbers: List<String>,
    val phoneNumberId: String? = null,
)
