/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.types

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/**
 * The outcome of blocking or unblocking a batch of phone numbers.
 *
 * A batch can partially succeed, so a block the service could not act on is reported in
 * [failedIds] rather than failing the whole call.
 *
 * @property succeededIds [List] IDs of the blocks the operation applied to. When blocking,
 *  one ID per distinct number in each request. Numbers that repeat, or that normalize to the
 *  same number, share one ID, and a number repeated in a later request can appear again.
 * @property failedIds [List] IDs of the blocks the operation did not apply to. When
 *  unblocking, a block of another user.
 */
@Parcelize
data class BlockedPhoneNumberBatchResult(
    val succeededIds: List<String>,
    val failedIds: List<String>,
) : Parcelable
