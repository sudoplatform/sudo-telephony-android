/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.domain.useCases.blockedPhoneNumber

import com.sudoplatform.sudotelephony.BaseTests
import com.sudoplatform.sudotelephony.SudoTelephonyClient.BlockedPhoneNumberException
import com.sudoplatform.sudotelephony.data.EntityDataFactory
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberSealer
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberService
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.ListBlockedPhoneNumbersInput
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.ListBlockedPhoneNumbersOutput
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.UnsealedBlockedPhoneNumbers
import com.sudoplatform.sudotelephony.internal.domain.entities.common.ListAPIResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.ListPartialResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.ListSuccessResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.PartialResultEntity
import io.kotlintest.shouldBe
import io.kotlintest.shouldThrow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.robolectric.RobolectricTestRunner

/**
 * Test the correct operation of [ListBlockedPhoneNumbersUseCase]: a page is retrieved and
 * handed to the [BlockedPhoneNumberSealer], and the result is a success only when every block
 * was unsealed.
 */
@RunWith(RobolectricTestRunner::class)
class ListBlockedPhoneNumbersUseCaseTest : BaseTests() {
    private val sealedPage =
        listOf(
            EntityDataFactory.sealedBlockedPhoneNumberEntity(id = "first"),
            EntityDataFactory.sealedBlockedPhoneNumberEntity(id = "second"),
        )

    private val mockBlockedPhoneNumberService by before {
        mock<BlockedPhoneNumberService>().stub {
            onBlocking { list(any()) } doReturn ListBlockedPhoneNumbersOutput(items = sealedPage, nextToken = "mockNextToken")
        }
    }
    private val mockSealer by before { mock<BlockedPhoneNumberSealer>() }

    private val instanceUnderTest by before {
        ListBlockedPhoneNumbersUseCase(mockBlockedPhoneNumberService, mockSealer, mockLogger)
    }

    @After
    fun fini() {
        verifyNoMoreInteractions(mockBlockedPhoneNumberService, mockSealer)
    }

    @Test
    fun `execute() should pass the scope and paging to the service and the page to the sealer`() =
        runTest {
            mockSealer.stub {
                on { unseal(any()) } doReturn UnsealedBlockedPhoneNumbers(unsealed = emptyList(), failed = emptyList())
            }

            instanceUnderTest.execute(
                ListBlockedPhoneNumbersUseCaseInput(phoneNumberId = "mockPhoneNumberId", limit = 9, nextToken = "token"),
            )

            verify(mockBlockedPhoneNumberService).list(
                eq(ListBlockedPhoneNumbersInput(phoneNumberId = "mockPhoneNumberId", limit = 9, nextToken = "token")),
            )
            verify(mockSealer).unseal(eq(sealedPage))
        }

    @Test
    fun `execute() should return a success with the next token when every block was unsealed`() =
        runTest {
            val unsealed =
                listOf(
                    EntityDataFactory.blockedPhoneNumberEntity(id = "first"),
                    EntityDataFactory.blockedPhoneNumberEntity(id = "second"),
                )
            mockSealer.stub {
                on { unseal(any()) } doReturn UnsealedBlockedPhoneNumbers(unsealed = unsealed, failed = emptyList())
            }

            val result = instanceUnderTest.execute(ListBlockedPhoneNumbersUseCaseInput())

            result shouldBe ListAPIResultEntity.Success(ListSuccessResultEntity(items = unsealed, nextToken = "mockNextToken"))
            verify(mockBlockedPhoneNumberService).list(eq(ListBlockedPhoneNumbersInput()))
            verify(mockSealer).unseal(any())
        }

    @Test
    fun `execute() should return a partial with the next token when a block could not be unsealed`() =
        runTest {
            val unsealed = listOf(EntityDataFactory.blockedPhoneNumberEntity(id = "first"))
            val failed =
                listOf(
                    PartialResultEntity(
                        EntityDataFactory.partialBlockedPhoneNumberEntity(id = "second"),
                        BlockedPhoneNumberException.UnsealingFailedException(
                            "Could not unseal blocked phone number second",
                            BlockedPhoneNumberException.KeyNotFoundException(),
                        ),
                    ),
                )
            mockSealer.stub {
                on { unseal(any()) } doReturn UnsealedBlockedPhoneNumbers(unsealed = unsealed, failed = failed)
            }

            val result = instanceUnderTest.execute(ListBlockedPhoneNumbersUseCaseInput())

            result shouldBe
                ListAPIResultEntity.Partial(
                    ListPartialResultEntity(items = unsealed, failed = failed, nextToken = "mockNextToken"),
                )
            verify(mockBlockedPhoneNumberService).list(any())
            verify(mockSealer).unseal(any())
        }

    @Test
    fun `execute() should return an empty success for an empty page`() =
        runTest {
            mockBlockedPhoneNumberService.stub {
                onBlocking { list(any()) } doReturn ListBlockedPhoneNumbersOutput(items = emptyList(), nextToken = null)
            }
            mockSealer.stub {
                on { unseal(any()) } doReturn UnsealedBlockedPhoneNumbers(unsealed = emptyList(), failed = emptyList())
            }

            instanceUnderTest.execute(ListBlockedPhoneNumbersUseCaseInput()) shouldBe
                ListAPIResultEntity.Success(ListSuccessResultEntity(items = emptyList(), nextToken = null))
            verify(mockBlockedPhoneNumberService).list(any())
            verify(mockSealer).unseal(eq(emptyList()))
        }

    @Test
    fun `execute() should throw a service failure without unsealing`() =
        runTest {
            val failure = BlockedPhoneNumberException.PhoneNumberNotFoundException("not found")
            mockBlockedPhoneNumberService.stub {
                onBlocking { list(any()) } doThrow failure
            }

            val error =
                shouldThrow<BlockedPhoneNumberException.PhoneNumberNotFoundException> {
                    instanceUnderTest.execute(ListBlockedPhoneNumbersUseCaseInput(phoneNumberId = "unknown"))
                }
            error shouldBe failure

            verify(mockBlockedPhoneNumberService).list(any())
        }
}
