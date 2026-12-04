/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.data.blockedPhoneNumber.transformers

import com.sudoplatform.sudotelephony.internal.data.common.transformers.SealedAttributeTransformer
import com.sudoplatform.sudotelephony.internal.data.phoneNumber.transformers.OwnerTransformer
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.PartialBlockedPhoneNumberEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.SealedBlockedPhoneNumberEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.ListAPIResultEntity
import com.sudoplatform.sudotelephony.internal.util.toDate
import com.sudoplatform.sudotelephony.types.BlockedPhoneNumber
import com.sudoplatform.sudotelephony.types.ListAPIResult
import com.sudoplatform.sudotelephony.types.PartialBlockedPhoneNumber
import com.sudoplatform.sudotelephony.types.PartialResult
import com.sudoplatform.sudotelephony.graphql.fragment.BlockedPhoneNumber as BlockedPhoneNumberFragment

/**
 * Transformer responsible for transforming a blocked phone number between the GraphQL
 * fragment, the entity types used in business logic, and the public type exposed to
 * consumers.
 *
 * The wire and sealed entity forms carry the sealed number verbatim; only
 * [fromSealedToEntity] produces a readable number, and it takes the already-unsealed value so
 * that no key material reaches this transformer.
 */
internal object BlockedPhoneNumberTransformer {
    /**
     * Map the GraphQL [data] to a sealed entity, leaving the blocked number sealed.
     */
    fun fromGraphQLToSealedEntity(data: BlockedPhoneNumberFragment): SealedBlockedPhoneNumberEntity =
        SealedBlockedPhoneNumberEntity(
            id = data.id,
            owner = data.owner,
            owners = data.owners.map { OwnerTransformer.fromGraphQLToEntity(it) },
            phoneNumberId = data.phoneNumberId,
            sealedValue = SealedAttributeTransformer.fromGraphQLToEntity(data.sealedValue),
            version = data.version,
            createdAt = data.createdAtEpochMs.toDate(),
            updatedAt = data.updatedAtEpochMs.toDate(),
        )

    /**
     * Combine a [sealed] block with its unsealed number.
     *
     * @param sealed [SealedBlockedPhoneNumberEntity] The block as the service returned it.
     * @param phoneNumber [String] The unsealed blocked number.
     * @return The readable [BlockedPhoneNumberEntity].
     */
    fun fromSealedToEntity(
        sealed: SealedBlockedPhoneNumberEntity,
        phoneNumber: String,
    ): BlockedPhoneNumberEntity =
        BlockedPhoneNumberEntity(
            id = sealed.id,
            owner = sealed.owner,
            owners = sealed.owners,
            phoneNumberId = sealed.phoneNumberId,
            phoneNumber = phoneNumber,
            version = sealed.version,
            createdAt = sealed.createdAt,
            updatedAt = sealed.updatedAt,
        )

    /**
     * Keep the fields of a [sealed] block that are never sealed, for a block whose number
     * could not be unsealed.
     */
    fun fromSealedToPartialEntity(sealed: SealedBlockedPhoneNumberEntity): PartialBlockedPhoneNumberEntity =
        PartialBlockedPhoneNumberEntity(
            id = sealed.id,
            owner = sealed.owner,
            owners = sealed.owners,
            phoneNumberId = sealed.phoneNumberId,
            version = sealed.version,
            createdAt = sealed.createdAt,
            updatedAt = sealed.updatedAt,
        )

    /**
     * Map an [entity] to the public [BlockedPhoneNumber] type.
     */
    fun fromEntityToApi(entity: BlockedPhoneNumberEntity): BlockedPhoneNumber =
        BlockedPhoneNumber(
            id = entity.id,
            owner = entity.owner,
            owners = entity.owners.map { OwnerTransformer.fromEntityToApi(it) },
            phoneNumberId = entity.phoneNumberId,
            phoneNumber = entity.phoneNumber,
            version = entity.version,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
        )

    /**
     * Map a partial [entity] to the public [PartialBlockedPhoneNumber] type.
     */
    fun fromPartialEntityToApi(entity: PartialBlockedPhoneNumberEntity): PartialBlockedPhoneNumber =
        PartialBlockedPhoneNumber(
            id = entity.id,
            owner = entity.owner,
            owners = entity.owners.map { OwnerTransformer.fromEntityToApi(it) },
            phoneNumberId = entity.phoneNumberId,
            version = entity.version,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
        )

    /**
     * Map a page of blocked phone number entities to the public [ListAPIResult] type.
     */
    fun fromListEntityToApi(
        entity: ListAPIResultEntity<BlockedPhoneNumberEntity, PartialBlockedPhoneNumberEntity>,
    ): ListAPIResult<BlockedPhoneNumber, PartialBlockedPhoneNumber> =
        when (entity) {
            is ListAPIResultEntity.Success ->
                ListAPIResult.Success(
                    ListAPIResult.ListSuccessResult(
                        items = entity.result.items.map { fromEntityToApi(it) },
                        nextToken = entity.result.nextToken,
                    ),
                )
            is ListAPIResultEntity.Partial ->
                ListAPIResult.Partial(
                    ListAPIResult.ListPartialResult(
                        items = entity.result.items.map { fromEntityToApi(it) },
                        failed =
                            entity.result.failed.map {
                                PartialResult(fromPartialEntityToApi(it.partial), it.cause)
                            },
                        nextToken = entity.result.nextToken,
                    ),
                )
        }
}
