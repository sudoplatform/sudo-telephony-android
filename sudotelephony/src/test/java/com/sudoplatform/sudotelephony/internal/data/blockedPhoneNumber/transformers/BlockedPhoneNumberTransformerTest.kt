/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.data.blockedPhoneNumber.transformers

import com.sudoplatform.sudotelephony.BaseTests
import com.sudoplatform.sudotelephony.SudoTelephonyClient.BlockedPhoneNumberException
import com.sudoplatform.sudotelephony.data.DataFactory
import com.sudoplatform.sudotelephony.data.EntityDataFactory
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberBatchResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.ListAPIResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.ListPartialResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.ListSuccessResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.PartialResultEntity
import com.sudoplatform.sudotelephony.types.BlockedPhoneNumber
import com.sudoplatform.sudotelephony.types.BlockedPhoneNumberBatchResult
import com.sudoplatform.sudotelephony.types.ListAPIResult
import com.sudoplatform.sudotelephony.types.Owner
import com.sudoplatform.sudotelephony.types.PartialBlockedPhoneNumber
import io.kotlintest.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Date

/**
 * Test the correct operation of [BlockedPhoneNumberTransformer] and
 * [BlockedPhoneNumberBatchResultTransformer]: the wire form keeps the number sealed, and the
 * entity and public forms carry every field.
 */
@RunWith(RobolectricTestRunner::class)
class BlockedPhoneNumberTransformerTest : BaseTests() {
    private val createdAt = Date(EntityDataFactory.CREATED_AT_EPOCH_MS.toLong())
    private val updatedAt = Date(EntityDataFactory.UPDATED_AT_EPOCH_MS.toLong())

    private val publicBlockedPhoneNumber =
        BlockedPhoneNumber(
            id = "mockBlockId",
            owner = "mockOwner",
            owners = listOf(Owner(id = "mockSudoId", issuer = "sudoplatform.sudoservice")),
            phoneNumberId = "mockPhoneNumberId",
            phoneNumber = "+14155559876",
            version = 1,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )

    private val publicPartialBlockedPhoneNumber =
        PartialBlockedPhoneNumber(
            id = "mockBlockId",
            owner = "mockOwner",
            owners = listOf(Owner(id = "mockSudoId", issuer = "sudoplatform.sudoservice")),
            phoneNumberId = "mockPhoneNumberId",
            version = 1,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )

    @Test
    fun `fromGraphQLToSealedEntity() should map every field and keep the number sealed`() {
        BlockedPhoneNumberTransformer.fromGraphQLToSealedEntity(DataFactory.blockedPhoneNumberFragment()) shouldBe
            EntityDataFactory.sealedBlockedPhoneNumberEntity()
    }

    @Test
    fun `fromGraphQLToSealedEntity() should map a block of every phone number`() {
        val result =
            BlockedPhoneNumberTransformer.fromGraphQLToSealedEntity(
                DataFactory.blockedPhoneNumberFragment(owners = emptyList(), phoneNumberId = null),
            )

        result.owners shouldBe emptyList()
        result.phoneNumberId shouldBe null
    }

    @Test
    fun `fromSealedToEntity() should combine the sealed block with its unsealed number`() {
        BlockedPhoneNumberTransformer.fromSealedToEntity(
            EntityDataFactory.sealedBlockedPhoneNumberEntity(),
            "+14155559876",
        ) shouldBe EntityDataFactory.blockedPhoneNumberEntity()
    }

    @Test
    fun `fromSealedToPartialEntity() should keep the fields that are never sealed`() {
        BlockedPhoneNumberTransformer.fromSealedToPartialEntity(EntityDataFactory.sealedBlockedPhoneNumberEntity()) shouldBe
            EntityDataFactory.partialBlockedPhoneNumberEntity()
    }

    @Test
    fun `fromEntityToApi() should map every field and expose the Sudo ID`() {
        val result = BlockedPhoneNumberTransformer.fromEntityToApi(EntityDataFactory.blockedPhoneNumberEntity())

        result shouldBe publicBlockedPhoneNumber
        result.sudoId shouldBe "mockSudoId"
    }

    @Test
    fun `fromPartialEntityToApi() should map every field and expose the Sudo ID`() {
        val result = BlockedPhoneNumberTransformer.fromPartialEntityToApi(EntityDataFactory.partialBlockedPhoneNumberEntity())

        result shouldBe publicPartialBlockedPhoneNumber
        result.sudoId shouldBe "mockSudoId"
    }

    @Test
    fun `fromListEntityToApi() should map a success page with its next token`() {
        val result =
            BlockedPhoneNumberTransformer.fromListEntityToApi(
                ListAPIResultEntity.Success(
                    ListSuccessResultEntity(
                        items = listOf(EntityDataFactory.blockedPhoneNumberEntity()),
                        nextToken = "mockNextToken",
                    ),
                ),
            )

        result shouldBe
            ListAPIResult.Success(
                ListAPIResult.ListSuccessResult(items = listOf(publicBlockedPhoneNumber), nextToken = "mockNextToken"),
            )
    }

    @Test
    fun `fromListEntityToApi() should map a partial page keeping each failed item and its cause`() {
        val cause = BlockedPhoneNumberException.UnsealingFailedException("Could not unseal blocked phone number mockBlockId")

        val result =
            BlockedPhoneNumberTransformer.fromListEntityToApi(
                ListAPIResultEntity.Partial(
                    ListPartialResultEntity(
                        items = listOf(EntityDataFactory.blockedPhoneNumberEntity()),
                        failed = listOf(PartialResultEntity(EntityDataFactory.partialBlockedPhoneNumberEntity(), cause)),
                        nextToken = null,
                    ),
                ),
            )

        val partial = result as ListAPIResult.Partial
        partial.result.items shouldBe listOf(publicBlockedPhoneNumber)
        partial.result.failed.size shouldBe 1
        partial.result.failed[0].partial shouldBe publicPartialBlockedPhoneNumber
        partial.result.failed[0].cause shouldBe cause
        partial.result.nextToken shouldBe null
    }

    @Test
    fun `BlockedPhoneNumberBatchResultTransformer should map the ids in both directions`() {
        val entity =
            BlockedPhoneNumberBatchResultTransformer.fromGraphQLToEntity(
                succeededIds = listOf("a", "b"),
                failedIds = listOf("c"),
            )

        entity shouldBe BlockedPhoneNumberBatchResultEntity(succeededIds = listOf("a", "b"), failedIds = listOf("c"))
        BlockedPhoneNumberBatchResultTransformer.fromEntityToApi(entity) shouldBe
            BlockedPhoneNumberBatchResult(succeededIds = listOf("a", "b"), failedIds = listOf("c"))
    }
}
