/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.data.common.transformers

import com.sudoplatform.sudotelephony.BaseTests
import com.sudoplatform.sudotelephony.data.DataFactory
import com.sudoplatform.sudotelephony.data.EntityDataFactory
import com.sudoplatform.sudotelephony.graphql.type.SealedAttributeInput
import io.kotlintest.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Test the correct operation of [SealedAttributeTransformer]: every field of a sealed value is
 * carried verbatim in both directions.
 */
@RunWith(RobolectricTestRunner::class)
class SealedAttributeTransformerTest : BaseTests() {
    @Test
    fun `fromGraphQLToEntity() should carry every field verbatim`() {
        val fragment =
            DataFactory.blockedPhoneNumberFragment(
                algorithm = "AES/CBC/PKCS7Padding",
                keyId = "someKeyId",
                base64EncodedSealedData = "someSealedData",
            )

        SealedAttributeTransformer.fromGraphQLToEntity(fragment.sealedValue) shouldBe
            EntityDataFactory.sealedAttributeEntity(
                algorithm = "AES/CBC/PKCS7Padding",
                keyId = "someKeyId",
                base64EncodedSealedData = "someSealedData",
            )
    }

    @Test
    fun `fromEntityToGraphQL() should carry every field verbatim`() {
        SealedAttributeTransformer.fromEntityToGraphQL(EntityDataFactory.sealedAttributeEntity()) shouldBe
            SealedAttributeInput(
                algorithm = "AES/GCM/NoPadding",
                keyId = "mockSymmetricKeyId",
                plainTextType = "string",
                base64EncodedSealedData = EntityDataFactory.SEALED_BLOCKED_NUMBER,
            )
    }
}
