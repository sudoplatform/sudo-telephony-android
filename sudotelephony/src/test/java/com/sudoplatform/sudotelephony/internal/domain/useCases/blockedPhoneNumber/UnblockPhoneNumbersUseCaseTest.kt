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
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberBatchResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberService
import com.sudoplatform.sudotelephony.internal.domain.entities.configuration.ConfigurationDataService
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
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.robolectric.RobolectricTestRunner

/**
 * Test the correct operation of [UnblockPhoneNumbersUseCase]: the IDs are sent in requests of
 * at most the configured limit, in order, and every failure surfaces as a
 * [BlockedPhoneNumberException].
 */
@RunWith(RobolectricTestRunner::class)
class UnblockPhoneNumbersUseCaseTest : BaseTests() {
    private val ids = (1..5).map { "id$it" }

    private val mockBlockedPhoneNumberService by before {
        mock<BlockedPhoneNumberService>().stub {
            onBlocking { unblock(any()) } doReturn
                BlockedPhoneNumberBatchResultEntity(succeededIds = listOf("id1"), failedIds = emptyList())
        }
    }
    private val mockConfigurationDataService by before {
        mock<ConfigurationDataService>().stub {
            onBlocking { getConfigurationData() } doReturn EntityDataFactory.configurationDataEntity(unblockPhoneNumbersLimit = 2)
        }
    }

    private val instanceUnderTest by before {
        UnblockPhoneNumbersUseCase(mockBlockedPhoneNumberService, mockConfigurationDataService, mockLogger)
    }

    @After
    fun fini() {
        verifyNoMoreInteractions(mockBlockedPhoneNumberService, mockConfigurationDataService)
    }

    @Test
    fun `execute() should return an empty result for no ids without reading the configuration`() =
        runTest {
            instanceUnderTest.execute(emptyList()) shouldBe
                BlockedPhoneNumberBatchResultEntity(succeededIds = emptyList(), failedIds = emptyList())
        }

    @Test
    fun `execute() should send the ids in ordered requests of the configured limit`() =
        runTest {
            mockBlockedPhoneNumberService.stub {
                onBlocking { unblock(any()) }.doReturn(
                    BlockedPhoneNumberBatchResultEntity(succeededIds = listOf("id1", "id2"), failedIds = emptyList()),
                    BlockedPhoneNumberBatchResultEntity(succeededIds = listOf("id3"), failedIds = listOf("id4")),
                    BlockedPhoneNumberBatchResultEntity(succeededIds = listOf("id5"), failedIds = emptyList()),
                )
            }

            val result = instanceUnderTest.execute(ids)

            result shouldBe
                BlockedPhoneNumberBatchResultEntity(
                    succeededIds = listOf("id1", "id2", "id3", "id5"),
                    failedIds = listOf("id4"),
                )
            verify(mockConfigurationDataService).getConfigurationData()
            val captor = argumentCaptor<List<String>>()
            verify(mockBlockedPhoneNumberService, times(3)).unblock(captor.capture())
            captor.allValues shouldBe listOf(listOf("id1", "id2"), listOf("id3", "id4"), listOf("id5"))
        }

    @Test
    fun `execute() should throw a failure in a later request after the earlier requests were sent`() =
        runTest {
            val failure = BlockedPhoneNumberException.ServiceException("service error")
            mockBlockedPhoneNumberService.stub {
                onBlocking { unblock(any()) }
                    .doReturn(BlockedPhoneNumberBatchResultEntity(succeededIds = listOf("id1", "id2"), failedIds = emptyList()))
                    .doThrow(failure)
            }

            val error =
                shouldThrow<BlockedPhoneNumberException.ServiceException> {
                    instanceUnderTest.execute(ids)
                }
            error shouldBe failure

            verify(mockConfigurationDataService).getConfigurationData()
            verify(mockBlockedPhoneNumberService, times(2)).unblock(any())
        }

    @Test
    fun `execute() should map a configuration failure to the BlockedPhoneNumberException of the same name`() =
        runTest {
            mockConfigurationDataService.stub {
                onBlocking { getConfigurationData() } doThrow ConfigurationDataException.FailedException("bad limit")
            }

            val error =
                shouldThrow<BlockedPhoneNumberException.FailedException> {
                    instanceUnderTest.execute(ids)
                }
            error.message shouldBe "bad limit"

            verify(mockConfigurationDataService).getConfigurationData()
        }

    @Test
    fun `execute() should map an unexpected failure to UnknownException`() =
        runTest {
            val failure = IllegalStateException("boom")
            mockBlockedPhoneNumberService.stub {
                onBlocking { unblock(any()) } doThrow failure
            }

            val error =
                shouldThrow<BlockedPhoneNumberException.UnknownException> {
                    instanceUnderTest.execute(ids)
                }
            error.cause shouldBe failure

            verify(mockConfigurationDataService).getConfigurationData()
            verify(mockBlockedPhoneNumberService).unblock(any())
        }
}
