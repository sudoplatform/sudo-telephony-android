/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.data.common.transformers

import com.sudoplatform.sudotelephony.graphql.type.SealedAttributeInput
import com.sudoplatform.sudotelephony.internal.domain.entities.common.SealedAttributeEntity
import com.sudoplatform.sudotelephony.graphql.fragment.BlockedPhoneNumber as BlockedPhoneNumberFragment

/**
 * Transformer responsible for transforming a value sealed by the client between its GraphQL
 * forms and the entity type used in business logic. The sealed data is carried verbatim.
 */
internal object SealedAttributeTransformer {
    /**
     * Map the sealed value of a GraphQL blocked phone number to its entity type.
     */
    fun fromGraphQLToEntity(data: BlockedPhoneNumberFragment.SealedValue): SealedAttributeEntity =
        SealedAttributeEntity(
            algorithm = data.algorithm,
            keyId = data.keyId,
            plainTextType = data.plainTextType,
            base64EncodedSealedData = data.base64EncodedSealedData,
        )

    /**
     * Map the [entity] to the GraphQL input type sent to the service.
     */
    fun fromEntityToGraphQL(entity: SealedAttributeEntity): SealedAttributeInput =
        SealedAttributeInput(
            algorithm = entity.algorithm,
            keyId = entity.keyId,
            plainTextType = entity.plainTextType,
            base64EncodedSealedData = entity.base64EncodedSealedData,
        )
}
