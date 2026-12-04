/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.data.blockedPhoneNumber

import com.sudoplatform.sudotelephony.BaseTests
import com.sudoplatform.sudotelephony.SudoTelephonyClient.BlockedPhoneNumberException
import com.sudoplatform.sudotelephony.data.EntityDataFactory
import com.sudoplatform.sudotelephony.internal.data.common.StringConstants
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.UnsealedBlockedPhoneNumbers
import com.sudoplatform.sudotelephony.internal.domain.entities.common.SealedAttributeEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.SymmetricSealingAlgorithmEntity
import com.sudoplatform.sudotelephony.keys.DeviceKeyManager.DeviceKeyManagerException
import com.sudoplatform.sudotelephony.keys.ServiceKeyManager
import com.sudoplatform.sudotelephony.keys.SymmetricKeyResult
import io.kotlintest.shouldBe
import io.kotlintest.shouldThrow
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.robolectric.RobolectricTestRunner

/**
 * Test the correct operation of [DefaultBlockedPhoneNumberSealer]: numbers are sealed with the
 * user's symmetric key and the configured algorithm, and each value is unsealed with the key
 * and algorithm recorded on it, a failure becoming a partial item rather than failing the page.
 */
@RunWith(RobolectricTestRunner::class)
class DefaultBlockedPhoneNumberSealerTest : BaseTests() {
    private val mockServiceKeyManager by before {
        mock<ServiceKeyManager>().stub {
            on { getOrCreateSymmetricKey() } doReturn SymmetricKeyResult(keyId = "mockSymmetricKeyId", created = false)
            on { sealStringWithSymmetricKeyId(any(), any(), any()) } doReturn EntityDataFactory.SEALED_BLOCKED_NUMBER
            on { symmetricKeyExists(any()) } doReturn true
            on { unsealStringWithSymmetricKeyId(any(), any(), any()) } doReturn "+14155559876"
        }
    }

    private val instanceUnderTest by before {
        DefaultBlockedPhoneNumberSealer(
            serviceKeyManager = mockServiceKeyManager,
            sealingAlgorithm = SymmetricSealingAlgorithmEntity.AES_GCM_NO_PADDING,
            logger = mockLogger,
        )
    }

    @After
    fun fini() {
        verifyNoMoreInteractions(mockServiceKeyManager)
    }

    @Test
    fun `seal() should not touch the key store for no numbers`() {
        instanceUnderTest.seal(emptyList()) shouldBe emptyList()
    }

    @Test
    fun `seal() should seal every number with one key and the default algorithm`() {
        val result = instanceUnderTest.seal(listOf("+14155550001", "+14155550002", "+14155550003"))

        result shouldBe
            List(3) {
                SealedAttributeEntity(
                    algorithm = "AES/GCM/NoPadding",
                    keyId = "mockSymmetricKeyId",
                    plainTextType = "string",
                    base64EncodedSealedData = EntityDataFactory.SEALED_BLOCKED_NUMBER,
                )
            }
        // The key is resolved once for the whole call.
        verify(mockServiceKeyManager).getOrCreateSymmetricKey()
        listOf("+14155550001", "+14155550002", "+14155550003").forEach {
            verify(mockServiceKeyManager).sealStringWithSymmetricKeyId(
                eq("mockSymmetricKeyId"),
                eq(it),
                eq(SymmetricSealingAlgorithmEntity.AES_GCM_NO_PADDING),
            )
        }
    }

    @Test
    fun `seal() should use and record the configured CBC algorithm`() {
        val cbcSealer =
            DefaultBlockedPhoneNumberSealer(
                serviceKeyManager = mockServiceKeyManager,
                sealingAlgorithm = SymmetricSealingAlgorithmEntity.AES_CBC_PKCS7_PADDING,
                logger = mockLogger,
            )

        val result = cbcSealer.seal(listOf("+14155550001"))

        result.single().algorithm shouldBe "AES/CBC/PKCS7Padding"
        verify(mockServiceKeyManager).getOrCreateSymmetricKey()
        verify(mockServiceKeyManager).sealStringWithSymmetricKeyId(
            eq("mockSymmetricKeyId"),
            eq("+14155550001"),
            eq(SymmetricSealingAlgorithmEntity.AES_CBC_PKCS7_PADDING),
        )
    }

    @Test
    fun `seal() should throw the key store failure`() {
        val failure = DeviceKeyManagerException.KeyGenerationException("no key")
        mockServiceKeyManager.stub {
            on { getOrCreateSymmetricKey() } doThrow failure
        }

        val error =
            shouldThrow<DeviceKeyManagerException.KeyGenerationException> {
                instanceUnderTest.seal(listOf("+14155550001"))
            }
        error shouldBe failure

        verify(mockServiceKeyManager).getOrCreateSymmetricKey()
    }

    @Test
    fun `unseal() should return an empty result for no items`() {
        instanceUnderTest.unseal(emptyList()) shouldBe UnsealedBlockedPhoneNumbers(unsealed = emptyList(), failed = emptyList())
    }

    @Test
    fun `unseal() should unseal with the key and algorithm recorded on the value`() {
        val result = instanceUnderTest.unseal(listOf(EntityDataFactory.sealedBlockedPhoneNumberEntity()))

        result shouldBe
            UnsealedBlockedPhoneNumbers(
                unsealed = listOf(EntityDataFactory.blockedPhoneNumberEntity()),
                failed = emptyList(),
            )
        verify(mockServiceKeyManager).symmetricKeyExists(eq("mockSymmetricKeyId"))
        verify(mockServiceKeyManager).unsealStringWithSymmetricKeyId(
            eq("mockSymmetricKeyId"),
            eq(EntityDataFactory.SEALED_BLOCKED_NUMBER),
            eq(SymmetricSealingAlgorithmEntity.AES_GCM_NO_PADDING),
        )
    }

    @Test
    fun `unseal() should unseal a CBC value with a sealer configured for GCM`() {
        instanceUnderTest.unseal(
            listOf(
                EntityDataFactory.sealedBlockedPhoneNumberEntity(
                    sealedValue = EntityDataFactory.sealedAttributeEntity(algorithm = "AES/CBC/PKCS7Padding"),
                ),
            ),
        )

        verify(mockServiceKeyManager).symmetricKeyExists(any())
        verify(mockServiceKeyManager).unsealStringWithSymmetricKeyId(
            any(),
            any(),
            eq(SymmetricSealingAlgorithmEntity.AES_CBC_PKCS7_PADDING),
        )
    }

    @Test
    fun `unseal() should return an unsupported algorithm as a partial without touching the key store`() {
        val result =
            instanceUnderTest.unseal(
                listOf(
                    EntityDataFactory.sealedBlockedPhoneNumberEntity(
                        sealedValue = EntityDataFactory.sealedAttributeEntity(algorithm = "RSAEncryptionOAEPAESGCM"),
                    ),
                ),
            )

        result.unsealed shouldBe emptyList()
        result.failed.single().partial shouldBe EntityDataFactory.partialBlockedPhoneNumberEntity()
        val cause = result.failed.single().cause
        (cause is BlockedPhoneNumberException.UnsealingFailedException) shouldBe true
        cause.message shouldBe "Could not unseal blocked phone number mockBlockId"
        (cause.cause is BlockedPhoneNumberException.FailedException) shouldBe true
        cause.cause?.message shouldBe "${StringConstants.UNSUPPORTED_SEALING_ALGORITHM_MSG} RSAEncryptionOAEPAESGCM"
    }

    @Test
    fun `unseal() should return a value whose key is not on the device as a partial with KeyNotFoundException`() {
        mockServiceKeyManager.stub {
            on { symmetricKeyExists(any()) } doReturn false
        }

        val result = instanceUnderTest.unseal(listOf(EntityDataFactory.sealedBlockedPhoneNumberEntity()))

        result.unsealed shouldBe emptyList()
        result.failed.single().partial shouldBe EntityDataFactory.partialBlockedPhoneNumberEntity()
        val cause = result.failed.single().cause
        (cause is BlockedPhoneNumberException.UnsealingFailedException) shouldBe true
        (cause.cause is BlockedPhoneNumberException.KeyNotFoundException) shouldBe true
        cause.cause?.message shouldBe StringConstants.BLOCKED_PHONE_NUMBER_KEY_NOT_FOUND_MSG

        verify(mockServiceKeyManager).symmetricKeyExists(eq("mockSymmetricKeyId"))
    }

    @Test
    fun `unseal() should return a decryption failure as a partial wrapped in UnsealingFailedException`() {
        val failure = DeviceKeyManagerException.DecryptionException("bad tag")
        mockServiceKeyManager.stub {
            on { unsealStringWithSymmetricKeyId(any(), any(), any()) } doThrow failure
        }

        val result = instanceUnderTest.unseal(listOf(EntityDataFactory.sealedBlockedPhoneNumberEntity()))

        result.unsealed shouldBe emptyList()
        val cause = result.failed.single().cause
        (cause is BlockedPhoneNumberException.UnsealingFailedException) shouldBe true
        cause.cause shouldBe failure

        verify(mockServiceKeyManager).symmetricKeyExists(any())
        verify(mockServiceKeyManager).unsealStringWithSymmetricKeyId(any(), any(), any())
    }

    @Test
    fun `unseal() should unseal the rest of a page in order when some items fail`() {
        mockServiceKeyManager.stub {
            on { symmetricKeyExists(eq("missingKeyId")) } doReturn false
            on { unsealStringWithSymmetricKeyId(any(), eq("corrupt"), any()) } doThrow
                DeviceKeyManagerException.DecryptionException("bad tag")
        }

        val result =
            instanceUnderTest.unseal(
                listOf(
                    EntityDataFactory.sealedBlockedPhoneNumberEntity(id = "first"),
                    EntityDataFactory.sealedBlockedPhoneNumberEntity(
                        id = "missingKey",
                        sealedValue = EntityDataFactory.sealedAttributeEntity(keyId = "missingKeyId"),
                    ),
                    EntityDataFactory.sealedBlockedPhoneNumberEntity(id = "third"),
                    EntityDataFactory.sealedBlockedPhoneNumberEntity(
                        id = "corrupt",
                        sealedValue = EntityDataFactory.sealedAttributeEntity(base64EncodedSealedData = "corrupt"),
                    ),
                    EntityDataFactory.sealedBlockedPhoneNumberEntity(id = "fifth"),
                ),
            )

        result.unsealed.map { it.id } shouldBe listOf("first", "third", "fifth")
        result.failed.map { it.partial.id } shouldBe listOf("missingKey", "corrupt")

        verify(mockServiceKeyManager, times(5)).symmetricKeyExists(any())
        verify(mockServiceKeyManager, times(4)).unsealStringWithSymmetricKeyId(any(), any(), any())
    }
}
