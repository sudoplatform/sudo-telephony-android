/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.data.blockedPhoneNumber

import com.amazonaws.services.cognitoidentity.model.NotAuthorizedException
import com.amplifyframework.api.graphql.GraphQLResponse
import com.sudoplatform.sudotelephony.BaseTests
import com.sudoplatform.sudotelephony.SudoTelephonyClient.BlockedPhoneNumberException
import com.sudoplatform.sudotelephony.api.ApiClient
import com.sudoplatform.sudotelephony.data.DataFactory
import com.sudoplatform.sudotelephony.data.EntityDataFactory
import com.sudoplatform.sudotelephony.internal.data.common.StringConstants
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockPhoneNumberRequestItem
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockPhoneNumbersRequest
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.ListBlockedPhoneNumbersInput
import com.sudoplatform.sudotelephony.types.PhoneNumberState
import com.sudoplatform.sudouser.exceptions.HTTP_STATUS_CODE_KEY
import io.kotlintest.shouldBe
import io.kotlintest.shouldThrow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.check
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.robolectric.RobolectricTestRunner
import java.util.Date

/**
 * Test the correct operation of [GraphQLBlockedPhoneNumberService]: each method sends one
 * request built from its input, maps the response, and maps every error to a
 * [BlockedPhoneNumberException].
 */
@RunWith(RobolectricTestRunner::class)
class GraphQLBlockedPhoneNumberServiceTest : BaseTests() {
    override val mockApiClient by before { mock<ApiClient>() }

    private val instanceUnderTest by before {
        GraphQLBlockedPhoneNumberService(mockApiClient, mockLogger)
    }

    private val blockRequest =
        BlockPhoneNumbersRequest(
            phoneNumbers =
                listOf(
                    BlockPhoneNumberRequestItem(
                        phoneNumber = "+14155559876",
                        sealedValue = EntityDataFactory.sealedAttributeEntity(),
                    ),
                ),
        )

    @After
    fun fini() {
        verifyNoMoreInteractions(mockApiClient)
    }

    private fun error(errorType: String): GraphQLResponse.Error =
        DataFactory.graphQLError(extensions = mapOf(StringConstants.ERROR_TYPE to errorType))

    private fun stubBlockError(error: GraphQLResponse.Error) {
        mockApiClient.stub {
            onBlocking { blockPhoneNumbersMutation(any()) } doReturn DataFactory.blockPhoneNumbersErrorResponse(error)
        }
    }

    @Test
    fun `block() should send every number with its sealed value and omit an unset phoneNumberId`() =
        runTest {
            mockApiClient.stub {
                onBlocking { blockPhoneNumbersMutation(any()) } doReturn DataFactory.blockPhoneNumbersMutationResponse()
            }

            instanceUnderTest.block(blockRequest)

            verify(mockApiClient).blockPhoneNumbersMutation(
                check {
                    it.phoneNumbers.size shouldBe 1
                    it.phoneNumbers[0].phoneNumber shouldBe "+14155559876"
                    it.phoneNumbers[0].sealedValue.algorithm shouldBe "AES/GCM/NoPadding"
                    it.phoneNumbers[0].sealedValue.keyId shouldBe "mockSymmetricKeyId"
                    it.phoneNumbers[0].sealedValue.plainTextType shouldBe "string"
                    it.phoneNumbers[0].sealedValue.base64EncodedSealedData shouldBe EntityDataFactory.SEALED_BLOCKED_NUMBER
                    it.phoneNumberId.getOrNull() shouldBe null
                },
            )
        }

    @Test
    fun `block() should send a set phoneNumberId`() =
        runTest {
            mockApiClient.stub {
                onBlocking { blockPhoneNumbersMutation(any()) } doReturn DataFactory.blockPhoneNumbersMutationResponse()
            }

            instanceUnderTest.block(blockRequest.copy(phoneNumberId = "mockPhoneNumberId"))

            verify(mockApiClient).blockPhoneNumbersMutation(
                check { it.phoneNumberId.getOrNull() shouldBe "mockPhoneNumberId" },
            )
        }

    @Test
    fun `block() should return the batch outcome the service reported`() =
        runTest {
            mockApiClient.stub {
                onBlocking { blockPhoneNumbersMutation(any()) } doReturn
                    DataFactory.blockPhoneNumbersMutationResponse(
                        succeededIds = listOf("blocked"),
                        failedIds = listOf("notBlocked"),
                    )
            }

            val result = instanceUnderTest.block(blockRequest)

            result.succeededIds shouldBe listOf("blocked")
            result.failedIds shouldBe listOf("notBlocked")

            verify(mockApiClient).blockPhoneNumbersMutation(any())
        }

    @Test
    fun `block() should throw PhoneNumberNotFoundException for an unknown phoneNumberId`() =
        runTest {
            stubBlockError(error("sudoplatform.telephony.PhoneNumberNotFound"))

            shouldThrow<BlockedPhoneNumberException.PhoneNumberNotFoundException> {
                instanceUnderTest.block(blockRequest)
            }

            verify(mockApiClient).blockPhoneNumbersMutation(any())
        }

    @Test
    fun `block() should throw InvalidPhoneNumberStateException carrying the reported state`() =
        runTest {
            stubBlockError(
                DataFactory.graphQLError(
                    extensions =
                        mapOf(
                            StringConstants.ERROR_TYPE to "sudoplatform.telephony.InvalidPhoneNumberState",
                            StringConstants.ERROR_INFO to mapOf("state" to "RELEASED"),
                        ),
                ),
            )

            val error =
                shouldThrow<BlockedPhoneNumberException.InvalidPhoneNumberStateException> {
                    instanceUnderTest.block(blockRequest)
                }
            error.state shouldBe PhoneNumberState.Released

            verify(mockApiClient).blockPhoneNumbersMutation(any())
        }

    @Test
    fun `block() should throw LimitExceededException for an over-sized request`() =
        runTest {
            stubBlockError(error("sudoplatform.LimitExceededError"))

            shouldThrow<BlockedPhoneNumberException.LimitExceededException> {
                instanceUnderTest.block(blockRequest)
            }

            verify(mockApiClient).blockPhoneNumbersMutation(any())
        }

    @Test
    fun `block() should throw InvalidArgumentException for an invalid number`() =
        runTest {
            stubBlockError(error("sudoplatform.InvalidArgumentError"))

            shouldThrow<BlockedPhoneNumberException.InvalidArgumentException> {
                instanceUnderTest.block(blockRequest)
            }

            verify(mockApiClient).blockPhoneNumbersMutation(any())
        }

    @Test
    fun `block() should throw AuthenticationException on HTTP 401`() =
        runTest {
            stubBlockError(DataFactory.graphQLError(extensions = mapOf(HTTP_STATUS_CODE_KEY to 401)))

            shouldThrow<BlockedPhoneNumberException.AuthenticationException> {
                instanceUnderTest.block(blockRequest)
            }

            verify(mockApiClient).blockPhoneNumbersMutation(any())
        }

    @Test
    fun `block() should throw FailedException on a server error`() =
        runTest {
            stubBlockError(DataFactory.graphQLError(extensions = mapOf(HTTP_STATUS_CODE_KEY to 503)))

            shouldThrow<BlockedPhoneNumberException.FailedException> {
                instanceUnderTest.block(blockRequest)
            }

            verify(mockApiClient).blockPhoneNumbersMutation(any())
        }

    @Test
    fun `block() should throw IdentityContextMissingException and ServiceException for those service errors`() =
        runTest {
            stubBlockError(error("sudoplatform.IdentityContextMissing"))
            shouldThrow<BlockedPhoneNumberException.IdentityContextMissingException> {
                instanceUnderTest.block(blockRequest)
            }

            stubBlockError(error("sudoplatform.ServiceError"))
            shouldThrow<BlockedPhoneNumberException.ServiceException> {
                instanceUnderTest.block(blockRequest)
            }

            verify(mockApiClient, times(2)).blockPhoneNumbersMutation(any())
        }

    @Test
    fun `block() should throw FailedException when result is null`() =
        runTest {
            mockApiClient.stub {
                onBlocking { blockPhoneNumbersMutation(any()) } doReturn DataFactory.blockPhoneNumbersEmptyResponse()
            }

            val error =
                shouldThrow<BlockedPhoneNumberException.FailedException> {
                    instanceUnderTest.block(blockRequest)
                }
            error.message shouldBe StringConstants.NO_BATCH_RESULT_ERROR_MSG

            verify(mockApiClient).blockPhoneNumbersMutation(any())
        }

    @Test
    fun `block() should throw AuthenticationException when the caller is not authorized`() =
        runTest {
            mockApiClient.stub {
                onBlocking { blockPhoneNumbersMutation(any()) } doThrow NotAuthorizedException("not authorized")
            }

            shouldThrow<BlockedPhoneNumberException.AuthenticationException> {
                instanceUnderTest.block(blockRequest)
            }

            verify(mockApiClient).blockPhoneNumbersMutation(any())
        }

    @Test
    fun `block() should throw UnknownException for unexpected errors`() =
        runTest {
            mockApiClient.stub {
                onBlocking { blockPhoneNumbersMutation(any()) } doThrow RuntimeException("network down")
            }

            shouldThrow<BlockedPhoneNumberException.UnknownException> {
                instanceUnderTest.block(blockRequest)
            }

            verify(mockApiClient).blockPhoneNumbersMutation(any())
        }

    @Test
    fun `unblock() should send the ids and return the batch outcome the service reported`() =
        runTest {
            mockApiClient.stub {
                onBlocking { unblockPhoneNumbersMutation(any()) } doReturn
                    DataFactory.unblockPhoneNumbersMutationResponse(
                        succeededIds = listOf("a"),
                        failedIds = listOf("b"),
                    )
            }

            val result = instanceUnderTest.unblock(listOf("a", "b"))

            result.succeededIds shouldBe listOf("a")
            result.failedIds shouldBe listOf("b")

            verify(mockApiClient).unblockPhoneNumbersMutation(check { it.ids shouldBe listOf("a", "b") })
        }

    @Test
    fun `unblock() should throw LimitExceededException for an over-sized request`() =
        runTest {
            mockApiClient.stub {
                onBlocking { unblockPhoneNumbersMutation(any()) } doReturn
                    DataFactory.unblockPhoneNumbersErrorResponse(error("sudoplatform.LimitExceededError"))
            }

            shouldThrow<BlockedPhoneNumberException.LimitExceededException> {
                instanceUnderTest.unblock(listOf("a"))
            }

            verify(mockApiClient).unblockPhoneNumbersMutation(any())
        }

    @Test
    fun `unblock() should throw FailedException when result is null`() =
        runTest {
            mockApiClient.stub {
                onBlocking { unblockPhoneNumbersMutation(any()) } doReturn DataFactory.unblockPhoneNumbersEmptyResponse()
            }

            shouldThrow<BlockedPhoneNumberException.FailedException> {
                instanceUnderTest.unblock(listOf("a"))
            }

            verify(mockApiClient).unblockPhoneNumbersMutation(any())
        }

    @Test
    fun `unblock() should throw UnknownException for unexpected errors`() =
        runTest {
            mockApiClient.stub {
                onBlocking { unblockPhoneNumbersMutation(any()) } doThrow RuntimeException("network down")
            }

            shouldThrow<BlockedPhoneNumberException.UnknownException> {
                instanceUnderTest.unblock(listOf("a"))
            }

            verify(mockApiClient).unblockPhoneNumbersMutation(any())
        }

    @Test
    fun `list() should map the fragment, owners, dates and next token`() =
        runTest {
            mockApiClient.stub {
                onBlocking { listBlockedPhoneNumbersQuery(any()) } doReturn
                    DataFactory.listBlockedPhoneNumbersQueryResponse(
                        blockedPhoneNumbers =
                            listOf(
                                DataFactory.blockedPhoneNumberFragment(id = "first"),
                                DataFactory.blockedPhoneNumberFragment(id = "second", owners = emptyList(), phoneNumberId = null),
                            ),
                        nextToken = "mockNextToken",
                    )
            }

            val result = instanceUnderTest.list(ListBlockedPhoneNumbersInput())

            result.items shouldBe
                listOf(
                    EntityDataFactory.sealedBlockedPhoneNumberEntity(id = "first"),
                    EntityDataFactory
                        .sealedBlockedPhoneNumberEntity(id = "second", phoneNumberId = null)
                        .copy(owners = emptyList()),
                )
            result.items[0].owners shouldBe listOf(EntityDataFactory.ownerEntity())
            result.items[0].createdAt shouldBe Date(EntityDataFactory.CREATED_AT_EPOCH_MS.toLong())
            result.items[0].updatedAt shouldBe Date(EntityDataFactory.UPDATED_AT_EPOCH_MS.toLong())
            result.nextToken shouldBe "mockNextToken"

            verify(mockApiClient).listBlockedPhoneNumbersQuery(any())
        }

    @Test
    fun `list() should omit every unset optional field`() =
        runTest {
            mockApiClient.stub {
                onBlocking { listBlockedPhoneNumbersQuery(any()) } doReturn DataFactory.listBlockedPhoneNumbersQueryResponse()
            }

            instanceUnderTest.list(ListBlockedPhoneNumbersInput())

            verify(mockApiClient).listBlockedPhoneNumbersQuery(
                check {
                    it.phoneNumberId.getOrNull() shouldBe null
                    it.limit.getOrNull() shouldBe null
                    it.nextToken.getOrNull() shouldBe null
                },
            )
        }

    @Test
    fun `list() should send every field the caller set`() =
        runTest {
            mockApiClient.stub {
                onBlocking { listBlockedPhoneNumbersQuery(any()) } doReturn DataFactory.listBlockedPhoneNumbersQueryResponse()
            }

            instanceUnderTest.list(
                ListBlockedPhoneNumbersInput(phoneNumberId = "mockPhoneNumberId", limit = 9, nextToken = "token"),
            )

            verify(mockApiClient).listBlockedPhoneNumbersQuery(
                check {
                    it.phoneNumberId.getOrNull() shouldBe "mockPhoneNumberId"
                    it.limit.getOrNull() shouldBe 9
                    it.nextToken.getOrNull() shouldBe "token"
                },
            )
        }

    @Test
    fun `list() should throw PhoneNumberNotFoundException for an unknown phoneNumberId`() =
        runTest {
            mockApiClient.stub {
                onBlocking { listBlockedPhoneNumbersQuery(any()) } doReturn
                    DataFactory.listBlockedPhoneNumbersErrorResponse(error("sudoplatform.telephony.PhoneNumberNotFound"))
            }

            shouldThrow<BlockedPhoneNumberException.PhoneNumberNotFoundException> {
                instanceUnderTest.list(ListBlockedPhoneNumbersInput(phoneNumberId = "unknown"))
            }

            verify(mockApiClient).listBlockedPhoneNumbersQuery(any())
        }

    @Test
    fun `list() should throw InvalidArgumentException for a bad next token`() =
        runTest {
            mockApiClient.stub {
                onBlocking { listBlockedPhoneNumbersQuery(any()) } doReturn
                    DataFactory.listBlockedPhoneNumbersErrorResponse(error("sudoplatform.InvalidArgumentError"))
            }

            shouldThrow<BlockedPhoneNumberException.InvalidArgumentException> {
                instanceUnderTest.list(ListBlockedPhoneNumbersInput(nextToken = "bad"))
            }

            verify(mockApiClient).listBlockedPhoneNumbersQuery(any())
        }

    @Test
    fun `list() should throw FailedException when result is null`() =
        runTest {
            mockApiClient.stub {
                onBlocking { listBlockedPhoneNumbersQuery(any()) } doReturn DataFactory.listBlockedPhoneNumbersEmptyResponse()
            }

            val error =
                shouldThrow<BlockedPhoneNumberException.FailedException> {
                    instanceUnderTest.list(ListBlockedPhoneNumbersInput())
                }
            error.message shouldBe StringConstants.NO_BLOCKED_PHONE_NUMBERS_ERROR_MSG

            verify(mockApiClient).listBlockedPhoneNumbersQuery(any())
        }

    @Test
    fun `list() should throw UnknownException for unexpected errors`() =
        runTest {
            mockApiClient.stub {
                onBlocking { listBlockedPhoneNumbersQuery(any()) } doThrow RuntimeException("network down")
            }

            shouldThrow<BlockedPhoneNumberException.UnknownException> {
                instanceUnderTest.list(ListBlockedPhoneNumbersInput())
            }

            verify(mockApiClient).listBlockedPhoneNumbersQuery(any())
        }
}
