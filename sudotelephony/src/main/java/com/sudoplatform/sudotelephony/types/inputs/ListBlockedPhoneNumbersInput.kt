/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.types.inputs

/**
 * Input object containing the properties used to list blocked numbers with
 * [com.sudoplatform.sudotelephony.SudoTelephonyClient.listBlockedPhoneNumbers].
 *
 * @property phoneNumberId [String] Identifier of the phone number whose blocks to list. `null`
 *  to list every block of the caller.
 * @property limit [Int] Maximum number of items per page.
 * @property nextToken [String] The token returned by the previous page. Omit for the first
 *  page. A token not issued by a previous call of this list is rejected.
 */
data class ListBlockedPhoneNumbersInput(
    val phoneNumberId: String? = null,
    val limit: Int? = null,
    val nextToken: String? = null,
)
