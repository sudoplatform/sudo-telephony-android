/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.domain.useCases.blockedPhoneNumber

import com.sudoplatform.sudotelephony.BaseTests
import com.sudoplatform.sudotelephony.SudoTelephonyClient.BlockedPhoneNumberException
import com.sudoplatform.sudotelephony.SudoTelephonyClient.ConfigurationDataException
import com.sudoplatform.sudotelephony.data.EntityDataFactory
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockPhoneNumberRequestItem
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockPhoneNumbersRequest
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberBatchResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberSealer
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberService
import com.sudoplatform.sudotelephony.internal.domain.entities.configuration.ConfigurationDataService
import com.sudoplatform.sudotelephony.keys.DeviceKeyManager.DeviceKeyManagerException
import io.kotlintest.shouldBe
import io.kotlintest.shouldThrow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.robolectric.RobolectricTestRunner

/**
 * Test the correct operation of [BlockPhoneNumbersUseCase]: the numbers are sealed once and
 * sent in requests of at most the configured limit, in order, and every failure surfaces as a
 * [BlockedPhoneNumberException].
 */
@RunWith(RobolectricTestRunner::class)
class BlockPhoneNumbersUseCaseTest : BaseTests() {
    private val numbers = (1..5).map { "+1415555000$it" }
    private val sealedValues = numbers.map { EntityDataFactory.sealedAttributeEntity(base64EncodedSealedData = "sealed$it") }

    private val mockBlockedPhoneNumberService by before {
        mock<BlockedPhoneNumberService>().stub {
            onBlocking { block(any()) } doReturn
                BlockedPhoneNumberBatchResultEntity(succeededIds = listOf("blockId"), failedIds = emptyList())
        }
    }
    private val mockSealer by before {
        mock<BlockedPhoneNumberSealer>().stub {
            on { seal(any()) } doReturn sealedValues
        }
    }
    private val mockConfigurationDataService by before {
        mock<ConfigurationDataService>().stub {
            onBlocking { getConfigurationData() } doReturn EntityDataFactory.configurationDataEntity(blockPhoneNumbersLimit = 2)
        }
    }

    private val instanceUnderTest by before {
        BlockPhoneNumbersUseCase(mockBlockedPhoneNumberService, mockSealer, mockConfigurationDataService, mockLogger)
    }

    @After
    fun fini() {
        verifyNoMoreInteractions(mockBlockedPhoneNumberService, mockSealer, mockConfigurationDataService)
    }

    private fun items(indices: IntRange) = indices.map { BlockPhoneNumberRequestItem(numbers[it], sealedValues[it]) }

    @Test
    fun `execute() should return an empty result for no numbers without reading the configuration or sealing`() =
        runTest {
            instanceUnderTest.execute(BlockPhoneNumbersUseCaseInput(phoneNumbers = emptyList())) shouldBe
                BlockedPhoneNumberBatchResultEntity(succeededIds = emptyList(), failedIds = emptyList())
        }

    @Test
    fun `execute() should seal once and send the numbers in ordered requests of the configured limit`() =
        runTest {
            mockBlockedPhoneNumberService.stub {
                onBlocking { block(any()) }.doReturn(
                    BlockedPhoneNumberBatchResultEntity(succeededIds = listOf("id1", "id2"), failedIds = emptyList()),
                    BlockedPhoneNumberBatchResultEntity(succeededIds = listOf("id3"), failedIds = listOf("id4")),
                    BlockedPhoneNumberBatchResultEntity(succeededIds = listOf("id5"), failedIds = emptyList()),
                )
            }

            val result =
                instanceUnderTest.execute(
                    BlockPhoneNumbersUseCaseInput(phoneNumbers = numbers, phoneNumberId = "mockPhoneNumberId"),
                )

            result shouldBe
                BlockedPhoneNumberBatchResultEntity(
                    succeededIds = listOf("id1", "id2", "id3", "id5"),
                    failedIds = listOf("id4"),
                )
            verify(mockConfigurationDataService).getConfigurationData()
            verify(mockSealer).seal(eq(numbers))
            val captor = argumentCaptor<BlockPhoneNumbersRequest>()
            verify(mockBlockedPhoneNumberService, times(3)).block(captor.capture())
            captor.allValues shouldBe
                listOf(
                    BlockPhoneNumbersRequest(items(0..1), "mockPhoneNumberId"),
                    BlockPhoneNumbersRequest(items(2..3), "mockPhoneNumberId"),
                    BlockPhoneNumbersRequest(items(4..4), "mockPhoneNumberId"),
                )
        }

    @Test
    fun `execute() should read the limit and seal before the first request`() =
        runTest {
            instanceUnderTest.execute(BlockPhoneNumbersUseCaseInput(phoneNumbers = numbers.take(1)))

            inOrder(mockConfigurationDataService, mockSealer, mockBlockedPhoneNumberService) {
                verify(mockConfigurationDataService).getConfigurationData()
                verify(mockSealer).seal(any())
                verify(mockBlockedPhoneNumberService).block(any())
            }
        }

    @Test
    fun `execute() should send a block of every phone number without a phoneNumberId`() =
        runTest {
            mockSealer.stub {
                on { seal(any()) } doReturn sealedValues.take(1)
            }

            instanceUnderTest.execute(BlockPhoneNumbersUseCaseInput(phoneNumbers = numbers.take(1)))

            verify(mockConfigurationDataService).getConfigurationData()
            verify(mockSealer).seal(any())
            verify(mockBlockedPhoneNumberService).block(eq(BlockPhoneNumbersRequest(items(0..0), null)))
        }

    @Test
    fun `execute() should throw a failure in a later request after the earlier requests were sent`() =
        runTest {
            val failure = BlockedPhoneNumberException.LimitExceededException("too many")
            mockBlockedPhoneNumberService.stub {
                onBlocking { block(any()) }
                    .doReturn(BlockedPhoneNumberBatchResultEntity(succeededIds = listOf("id1", "id2"), failedIds = emptyList()))
                    .doThrow(failure)
            }

            val error =
                shouldThrow<BlockedPhoneNumberException.LimitExceededException> {
                    instanceUnderTest.execute(BlockPhoneNumbersUseCaseInput(phoneNumbers = numbers))
                }
            error shouldBe failure

            verify(mockConfigurationDataService).getConfigurationData()
            verify(mockSealer).seal(any())
            // The first request was applied, the second failed and the third was never sent.
            verify(mockBlockedPhoneNumberService, times(2)).block(any())
        }

    @Test
    fun `execute() should map a configuration AuthenticationException to BlockedPhoneNumberException`() =
        runTest {
            mockConfigurationDataService.stub {
                onBlocking { getConfigurationData() } doThrow ConfigurationDataException.AuthenticationException("expired")
            }

            val error =
                shouldThrow<BlockedPhoneNumberException.AuthenticationException> {
                    instanceUnderTest.execute(BlockPhoneNumbersUseCaseInput(phoneNumbers = numbers))
                }
            error.message shouldBe "expired"

            verify(mockConfigurationDataService).getConfigurationData()
        }

    @Test
    fun `execute() should map a configuration UnknownException keeping its cause`() =
        runTest {
            val cause = RuntimeException("network down")
            mockConfigurationDataService.stub {
                onBlocking { getConfigurationData() } doThrow ConfigurationDataException.UnknownException(cause)
            }

            val error =
                shouldThrow<BlockedPhoneNumberException.UnknownException> {
                    instanceUnderTest.execute(BlockPhoneNumbersUseCaseInput(phoneNumbers = numbers))
                }
            error.cause shouldBe cause

            verify(mockConfigurationDataService).getConfigurationData()
        }

    @Test
    fun `execute() should map a key store failure to UnknownException without sending a request`() =
        runTest {
            val failure = DeviceKeyManagerException.KeyGenerationException("no key")
            mockSealer.stub {
                on { seal(any()) } doThrow failure
            }

            val error =
                shouldThrow<BlockedPhoneNumberException.UnknownException> {
                    instanceUnderTest.execute(BlockPhoneNumbersUseCaseInput(phoneNumbers = numbers))
                }
            error.cause shouldBe failure

            verify(mockConfigurationDataService).getConfigurationData()
            verify(mockSealer).seal(any())
        }
}
