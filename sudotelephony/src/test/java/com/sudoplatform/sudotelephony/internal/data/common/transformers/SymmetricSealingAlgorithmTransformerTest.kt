/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.data.common.transformers

import com.sudoplatform.sudotelephony.BaseTests
import com.sudoplatform.sudotelephony.internal.domain.entities.common.SymmetricSealingAlgorithmEntity
import com.sudoplatform.sudotelephony.types.SymmetricSealingAlgorithm
import io.kotlintest.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Test the correct operation of [SymmetricSealingAlgorithmTransformer] and of reading the
 * algorithm recorded on a sealed value.
 */
@RunWith(RobolectricTestRunner::class)
class SymmetricSealingAlgorithmTransformerTest : BaseTests() {
    @Test
    fun `fromApiToEntity() should map every algorithm`() {
        SymmetricSealingAlgorithmTransformer.fromApiToEntity(SymmetricSealingAlgorithm.AES_GCM_NO_PADDING) shouldBe
            SymmetricSealingAlgorithmEntity.AES_GCM_NO_PADDING
        SymmetricSealingAlgorithmTransformer.fromApiToEntity(SymmetricSealingAlgorithm.AES_CBC_PKCS7_PADDING) shouldBe
            SymmetricSealingAlgorithmEntity.AES_CBC_PKCS7_PADDING
    }

    @Test
    fun `fromApiToEntity() should keep the algorithm name`() {
        SymmetricSealingAlgorithm.entries.forEach {
            SymmetricSealingAlgorithmTransformer.fromApiToEntity(it).algorithmName shouldBe it.algorithmName
        }
    }

    @Test
    fun `fromAlgorithmName() should round trip every algorithm`() {
        SymmetricSealingAlgorithmEntity.entries.forEach {
            SymmetricSealingAlgorithmEntity.fromAlgorithmName(it.algorithmName) shouldBe it
        }
        SymmetricSealingAlgorithmEntity.fromAlgorithmName("AES/GCM/NoPadding") shouldBe
            SymmetricSealingAlgorithmEntity.AES_GCM_NO_PADDING
        SymmetricSealingAlgorithmEntity.fromAlgorithmName("AES/CBC/PKCS7Padding") shouldBe
            SymmetricSealingAlgorithmEntity.AES_CBC_PKCS7_PADDING
    }

    @Test
    fun `fromAlgorithmName() should return null for an algorithm that is not symmetric`() {
        SymmetricSealingAlgorithmEntity.fromAlgorithmName("RSAEncryptionOAEPAESGCM") shouldBe null
    }
}
