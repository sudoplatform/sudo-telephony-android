/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.data.blockedPhoneNumber.transformers

import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberBatchResultEntity
import com.sudoplatform.sudotelephony.types.BlockedPhoneNumberBatchResult

/**
 * Transformer responsible for transforming the outcome of a block or unblock request between
 * the entity type used in business logic and the public type exposed to consumers.
 *
 * Apollo generates a separate result type per mutation, so the wire form is passed as its
 * succeeded and failed IDs.
 */
internal object BlockedPhoneNumberBatchResultTransformer {
    /** Map the succeeded and failed IDs the service reported to an entity. */
    fun fromGraphQLToEntity(
        succeededIds: List<String>,
        failedIds: List<String>,
    ): BlockedPhoneNumberBatchResultEntity =
        BlockedPhoneNumberBatchResultEntity(
            succeededIds = succeededIds,
            failedIds = failedIds,
        )

    /** Map the [entity] to its public [BlockedPhoneNumberBatchResult] type. */
    fun fromEntityToApi(entity: BlockedPhoneNumberBatchResultEntity): BlockedPhoneNumberBatchResult =
        BlockedPhoneNumberBatchResult(
            succeededIds = entity.succeededIds,
            failedIds = entity.failedIds,
        )
}
