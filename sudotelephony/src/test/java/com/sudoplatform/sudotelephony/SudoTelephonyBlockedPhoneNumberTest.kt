/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony

import com.sudoplatform.sudokeymanager.KeyManagerInterface
import com.sudoplatform.sudotelephony.SudoTelephonyClient.BlockedPhoneNumberException
import com.sudoplatform.sudotelephony.data.DataFactory
import com.sudoplatform.sudotelephony.data.EntityDataFactory
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberBatchResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.ListAPIResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.ListPartialResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.ListSuccessResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.PartialResultEntity
import com.sudoplatform.sudotelephony.internal.domain.useCases.UseCaseFactory
import com.sudoplatform.sudotelephony.internal.domain.useCases.blockedPhoneNumber.BlockPhoneNumbersUseCase
import com.sudoplatform.sudotelephony.internal.domain.useCases.blockedPhoneNumber.ListBlockedPhoneNumbersUseCase
import com.sudoplatform.sudotelephony.internal.domain.useCases.blockedPhoneNumber.ListBlockedPhoneNumbersUseCaseInput
import com.sudoplatform.sudotelephony.internal.domain.useCases.blockedPhoneNumber.UnblockPhoneNumbersUseCase
import com.sudoplatform.sudotelephony.keys.ServiceKeyManager
import com.sudoplatform.sudotelephony.types.BlockedPhoneNumber
import com.sudoplatform.sudotelephony.types.BlockedPhoneNumberBatchResult
import com.sudoplatform.sudotelephony.types.ListAPIResult
import com.sudoplatform.sudotelephony.types.Owner
import com.sudoplatform.sudotelephony.types.SymmetricSealingAlgorithm
import com.sudoplatform.sudotelephony.types.inputs.BlockPhoneNumbersInput
import com.sudoplatform.sudotelephony.types.inputs.ListBlockedPhoneNumbersInput
import com.sudoplatform.sudotelephony.types.inputs.UnblockPhoneNumbersInput
import io.kotlintest.shouldBe
import io.kotlintest.shouldThrow
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.check
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.robolectric.RobolectricTestRunner
import java.util.Date

/**
 * Test the correct operation of [SudoTelephonyClient.blockPhoneNumbers],
 * [SudoTelephonyClient.unblockPhoneNumbers], [SudoTelephonyClient.listBlockedPhoneNumbers] and
 * [SudoTelephonyClient.Builder.setSymmetricSealingAlgorithm] using mocks and spies.
 */
@RunWith(RobolectricTestRunner::class)
class SudoTelephonyBlockedPhoneNumberTest : BaseTests() {
    private val mockServiceKeyManager by before { mock<ServiceKeyManager>() }

    private val mockBlockUseCase by before {
        mock<BlockPhoneNumbersUseCase>().stub {
            onBlocking { execute(any()) } doReturn
                BlockedPhoneNumberBatchResultEntity(
                    succeededIds = listOf("blocked"),
                    failedIds = listOf("notBlocked"),
                )
        }
    }

    private val mockUnblockUseCase by before {
        mock<UnblockPhoneNumbersUseCase>().stub {
            onBlocking { execute(any()) } doReturn
                BlockedPhoneNumberBatchResultEntity(
                    succeededIds = listOf("unblocked"),
                    failedIds = listOf("otherUsers"),
                )
        }
    }

    private val mockListUseCase by before {
        mock<ListBlockedPhoneNumbersUseCase>().stub {
            onBlocking { execute(any()) } doReturn
                ListAPIResultEntity.Success(
                    ListSuccessResultEntity(
                        items = listOf(EntityDataFactory.blockedPhoneNumberEntity()),
                        nextToken = "mockNextToken",
                    ),
                )
        }
    }

    private val mockUseCaseFactory by before {
        mock<UseCaseFactory>().stub {
            on { createBlockPhoneNumbersUseCase() } doReturn mockBlockUseCase
            on { createUnblockPhoneNumbersUseCase() } doReturn mockUnblockUseCase
            on { createListBlockedPhoneNumbersUseCase() } doReturn mockListUseCase
        }
    }

    private val client by before {
        DefaultSudoTelephonyClient(
            context = mockContext,
            apiClient = mockApiClient,
            sudoUserClient = mockUserClient,
            serviceKeyManager = mockServiceKeyManager,
            logger = mockLogger,
            useCaseFactory = mockUseCaseFactory,
        )
    }

    /** Key store for clients built with the [SudoTelephonyClient.Builder]. */
    private val mockKeyManager by before {
        mock<KeyManagerInterface>().stub {
            on { getPassword(any()) } doReturn "mockSymmetricKeyId".toByteArray()
            on { getSymmetricKeyData(any()) } doReturn ByteArray(32)
            on { createRandomData(any()) } doAnswer { ByteArray(it.getArgument(0)) }
            on {
                encryptWithSymmetricKey(
                    any<String>(),
                    any<ByteArray>(),
                    any<ByteArray>(),
                    any<KeyManagerInterface.SymmetricEncryptionAlgorithm>(),
                )
            } doReturn ByteArray(16)
        }
    }

    @After
    fun fini() {
        verifyNoMoreInteractions(
            mockContext,
            mockUserClient,
            mockApiClient,
            mockServiceKeyManager,
            mockUseCaseFactory,
            mockBlockUseCase,
            mockUnblockUseCase,
            mockListUseCase,
        )
    }

    private fun builtClient(algorithm: SymmetricSealingAlgorithm? = null): SudoTelephonyClient {
        mockApiClient.stub {
            onBlocking { getTelephonyConfigQuery() } doReturn DataFactory.getTelephonyConfigQueryResponse()
            onBlocking { blockPhoneNumbersMutation(any()) } doReturn DataFactory.blockPhoneNumbersMutationResponse()
        }
        val builder =
            SudoTelephonyClient
                .builder()
                .setContext(mockContext)
                .setSudoUserClient(mockUserClient)
                .setApiClient(mockApiClient)
                .setKeyManager(mockKeyManager)
                .setLogger(mockLogger)
        algorithm?.let { builder.setSymmetricSealingAlgorithm(it) }
        return builder.build()
    }

    @Test
    fun `blockPhoneNumbers() should pass the numbers and phone number and return the outcome`() =
        runTest {
            val deferredResult =
                async(StandardTestDispatcher(testScheduler)) {
                    client.blockPhoneNumbers(
                        BlockPhoneNumbersInput(
                            phoneNumbers = listOf("+14155559876", "+14155559877"),
                            phoneNumberId = "mockPhoneNumberId",
                        ),
                    )
                }
            deferredResult.start()
            val result = deferredResult.await()

            result shouldBe BlockedPhoneNumberBatchResult(listOf("blocked"), listOf("notBlocked"))

            verify(mockUseCaseFactory).createBlockPhoneNumbersUseCase()
            verify(mockBlockUseCase).execute(
                check {
                    it.phoneNumbers shouldBe listOf("+14155559876", "+14155559877")
                    it.phoneNumberId shouldBe "mockPhoneNumberId"
                },
            )
        }

    @Test
    fun `blockPhoneNumbers() should block for every phone number when no phone number is given`() =
        runTest {
            val deferredResult =
                async(StandardTestDispatcher(testScheduler)) {
                    client.blockPhoneNumbers(BlockPhoneNumbersInput(phoneNumbers = listOf("+14155559876")))
                }
            deferredResult.start()
            deferredResult.await()

            verify(mockUseCaseFactory).createBlockPhoneNumbersUseCase()
            verify(mockBlockUseCase).execute(check { it.phoneNumberId shouldBe null })
        }

    @Test
    fun `blockPhoneNumbers() should throw when the use case throws`() =
        runTest {
            mockBlockUseCase.stub {
                onBlocking { execute(any()) } doThrow BlockedPhoneNumberException.PhoneNumberNotFoundException()
            }

            val deferredResult =
                async(StandardTestDispatcher(testScheduler)) {
                    shouldThrow<BlockedPhoneNumberException.PhoneNumberNotFoundException> {
                        client.blockPhoneNumbers(BlockPhoneNumbersInput(phoneNumbers = listOf("+14155559876")))
                    }
                }
            deferredResult.start()
            deferredResult.await()

            verify(mockUseCaseFactory).createBlockPhoneNumbersUseCase()
            verify(mockBlockUseCase).execute(any())
        }

    @Test
    fun `unblockPhoneNumbers() should pass the ids and return the outcome`() =
        runTest {
            val deferredResult =
                async(StandardTestDispatcher(testScheduler)) {
                    client.unblockPhoneNumbers(UnblockPhoneNumbersInput(ids = listOf("unblocked", "otherUsers")))
                }
            deferredResult.start()
            val result = deferredResult.await()

            result shouldBe BlockedPhoneNumberBatchResult(listOf("unblocked"), listOf("otherUsers"))

            verify(mockUseCaseFactory).createUnblockPhoneNumbersUseCase()
            verify(mockUnblockUseCase).execute(check { it shouldBe listOf("unblocked", "otherUsers") })
        }

    @Test
    fun `unblockPhoneNumbers() should throw when the use case throws`() =
        runTest {
            mockUnblockUseCase.stub {
                onBlocking { execute(any()) } doThrow BlockedPhoneNumberException.LimitExceededException()
            }

            val deferredResult =
                async(StandardTestDispatcher(testScheduler)) {
                    shouldThrow<BlockedPhoneNumberException.LimitExceededException> {
                        client.unblockPhoneNumbers(UnblockPhoneNumbersInput(ids = listOf("a")))
                    }
                }
            deferredResult.start()
            deferredResult.await()

            verify(mockUseCaseFactory).createUnblockPhoneNumbersUseCase()
            verify(mockUnblockUseCase).execute(any())
        }

    @Test
    fun `listBlockedPhoneNumbers() should return the readable page and next token`() =
        runTest {
            val deferredResult =
                async(StandardTestDispatcher(testScheduler)) {
                    client.listBlockedPhoneNumbers(
                        ListBlockedPhoneNumbersInput(
                            phoneNumberId = "mockPhoneNumberId",
                            limit = 5,
                            nextToken = "token",
                        ),
                    )
                }
            deferredResult.start()
            val result = deferredResult.await()

            result shouldBe
                ListAPIResult.Success(
                    ListAPIResult.ListSuccessResult(
                        items =
                            listOf(
                                BlockedPhoneNumber(
                                    id = "mockBlockId",
                                    owner = "mockOwner",
                                    owners = listOf(Owner(id = "mockSudoId", issuer = "sudoplatform.sudoservice")),
                                    phoneNumberId = "mockPhoneNumberId",
                                    phoneNumber = "+14155559876",
                                    version = 1,
                                    createdAt = Date(EntityDataFactory.CREATED_AT_EPOCH_MS.toLong()),
                                    updatedAt = Date(EntityDataFactory.UPDATED_AT_EPOCH_MS.toLong()),
                                ),
                            ),
                        nextToken = "mockNextToken",
                    ),
                )
            (result as ListAPIResult.Success)
                .result.items
                .first()
                .sudoId shouldBe "mockSudoId"

            verify(mockUseCaseFactory).createListBlockedPhoneNumbersUseCase()
            verify(mockListUseCase).execute(
                check {
                    it shouldBe
                        ListBlockedPhoneNumbersUseCaseInput(
                            phoneNumberId = "mockPhoneNumberId",
                            limit = 5,
                            nextToken = "token",
                        )
                },
            )
        }

    @Test
    fun `listBlockedPhoneNumbers() should list every block when called without input`() =
        runTest {
            val deferredResult =
                async(StandardTestDispatcher(testScheduler)) {
                    client.listBlockedPhoneNumbers()
                }
            deferredResult.start()
            deferredResult.await()

            verify(mockUseCaseFactory).createListBlockedPhoneNumbersUseCase()
            verify(mockListUseCase).execute(check { it shouldBe ListBlockedPhoneNumbersUseCaseInput() })
        }

    @Test
    fun `listBlockedPhoneNumbers() should return the readable and unreadable blocks of a partial page`() =
        runTest {
            val unsealingFailure = BlockedPhoneNumberException.UnsealingFailedException("bad")
            mockListUseCase.stub {
                onBlocking { execute(any()) } doReturn
                    ListAPIResultEntity.Partial(
                        ListPartialResultEntity(
                            items = listOf(EntityDataFactory.blockedPhoneNumberEntity(id = "readable")),
                            failed =
                                listOf(
                                    PartialResultEntity(
                                        EntityDataFactory.partialBlockedPhoneNumberEntity(id = "unreadable"),
                                        unsealingFailure,
                                    ),
                                ),
                            nextToken = "mockNextToken",
                        ),
                    )
            }

            val deferredResult =
                async(StandardTestDispatcher(testScheduler)) {
                    client.listBlockedPhoneNumbers()
                }
            deferredResult.start()
            val result = deferredResult.await()

            val page = (result as ListAPIResult.Partial).result
            page.items.map { it.id } shouldBe listOf("readable")
            page.failed.size shouldBe 1
            with(page.failed.first()) {
                partial.id shouldBe "unreadable"
                partial.phoneNumberId shouldBe "mockPhoneNumberId"
                partial.sudoId shouldBe "mockSudoId"
                cause shouldBe unsealingFailure
            }
            page.nextToken shouldBe "mockNextToken"

            verify(mockUseCaseFactory).createListBlockedPhoneNumbersUseCase()
            verify(mockListUseCase).execute(any())
        }

    @Test
    fun `listBlockedPhoneNumbers() should throw when the use case throws`() =
        runTest {
            mockListUseCase.stub {
                onBlocking { execute(any()) } doThrow BlockedPhoneNumberException.InvalidArgumentException()
            }

            val deferredResult =
                async(StandardTestDispatcher(testScheduler)) {
                    shouldThrow<BlockedPhoneNumberException.InvalidArgumentException> {
                        client.listBlockedPhoneNumbers(ListBlockedPhoneNumbersInput(nextToken = "bad"))
                    }
                }
            deferredResult.start()
            deferredResult.await()

            verify(mockUseCaseFactory).createListBlockedPhoneNumbersUseCase()
            verify(mockListUseCase).execute(any())
        }

    @Test
    fun `a client built without a sealing algorithm should seal blocked numbers with AES-GCM`() =
        runTest {
            val telephonyClient = builtClient()

            val deferredResult =
                async(StandardTestDispatcher(testScheduler)) {
                    telephonyClient.blockPhoneNumbers(BlockPhoneNumbersInput(phoneNumbers = listOf("+14155559876")))
                }
            deferredResult.start()
            deferredResult.await() shouldBe BlockedPhoneNumberBatchResult(listOf("mockBlockId"), emptyList())

            verify(mockKeyManager).createRandomData(12)
            verify(mockKeyManager).encryptWithSymmetricKey(
                eq("mockSymmetricKeyId"),
                any<ByteArray>(),
                any<ByteArray>(),
                eq(KeyManagerInterface.SymmetricEncryptionAlgorithm.AES_GCM_256),
            )
            verify(mockApiClient).getTelephonyConfigQuery()
            verify(mockApiClient).blockPhoneNumbersMutation(
                check {
                    it.phoneNumbers
                        .single()
                        .sealedValue.algorithm shouldBe "AES/GCM/NoPadding"
                    it.phoneNumbers
                        .single()
                        .sealedValue.keyId shouldBe "mockSymmetricKeyId"
                },
            )
        }

    @Test
    fun `a client built with AES-CBC should seal blocked numbers with AES-CBC`() =
        runTest {
            val telephonyClient = builtClient(SymmetricSealingAlgorithm.AES_CBC_PKCS7_PADDING)

            val deferredResult =
                async(StandardTestDispatcher(testScheduler)) {
                    telephonyClient.blockPhoneNumbers(BlockPhoneNumbersInput(phoneNumbers = listOf("+14155559876")))
                }
            deferredResult.start()
            deferredResult.await()

            verify(mockKeyManager).createRandomData(16)
            verify(mockKeyManager).encryptWithSymmetricKey(
                eq("mockSymmetricKeyId"),
                any<ByteArray>(),
                any<ByteArray>(),
                eq(KeyManagerInterface.SymmetricEncryptionAlgorithm.AES_CBC_PKCS7_256),
            )
            verify(mockApiClient).getTelephonyConfigQuery()
            verify(mockApiClient).blockPhoneNumbersMutation(
                check {
                    it.phoneNumbers
                        .single()
                        .sealedValue.algorithm shouldBe "AES/CBC/PKCS7Padding"
                },
            )
        }
}
