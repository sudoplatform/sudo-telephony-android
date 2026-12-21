/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.data.blockedPhoneNumber

import com.amazonaws.services.cognitoidentity.model.NotAuthorizedException
import com.apollographql.apollo.api.Optional
import com.sudoplatform.sudologging.Logger
import com.sudoplatform.sudotelephony.SudoTelephonyClient.BlockedPhoneNumberException
import com.sudoplatform.sudotelephony.api.ApiClient
import com.sudoplatform.sudotelephony.graphql.type.BlockPhoneNumberInput
import com.sudoplatform.sudotelephony.graphql.type.BlockPhoneNumbersInput
import com.sudoplatform.sudotelephony.graphql.type.UnblockPhoneNumbersInput
import com.sudoplatform.sudotelephony.internal.data.blockedPhoneNumber.transformers.BlockedPhoneNumberBatchResultTransformer
import com.sudoplatform.sudotelephony.internal.data.blockedPhoneNumber.transformers.BlockedPhoneNumberTransformer
import com.sudoplatform.sudotelephony.internal.data.common.StringConstants
import com.sudoplatform.sudotelephony.internal.data.common.toLogSummary
import com.sudoplatform.sudotelephony.internal.data.common.transformers.ErrorTransformer
import com.sudoplatform.sudotelephony.internal.data.common.transformers.SealedAttributeTransformer
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockPhoneNumbersRequest
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberBatchResultEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberService
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.ListBlockedPhoneNumbersOutput
import com.sudoplatform.sudotelephony.graphql.type.ListBlockedPhoneNumbersInput as ListBlockedPhoneNumbersInputGraphQL
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.ListBlockedPhoneNumbersInput as ListBlockedPhoneNumbersInputEntity

/**
 * Implementation of the [BlockedPhoneNumberService] using the GraphQL API of the Sudo
 * Telephony service. Each method sends exactly one request.
 *
 * @property apiClient [ApiClient] Used to make the GraphQL calls.
 * @property logger [Logger] Errors and diagnostic information are logged here. Blocked
 *  numbers are never logged.
 */
internal class GraphQLBlockedPhoneNumberService(
    private val apiClient: ApiClient,
    private val logger: Logger,
) : BlockedPhoneNumberService {
    override suspend fun block(request: BlockPhoneNumbersRequest): BlockedPhoneNumberBatchResultEntity {
        logger.debug("blockPhoneNumbers count: ${request.phoneNumbers.size} phoneNumberId: ${request.phoneNumberId}")
        try {
            val mutationResponse =
                apiClient.blockPhoneNumbersMutation(
                    BlockPhoneNumbersInput(
                        phoneNumbers =
                            request.phoneNumbers.map {
                                BlockPhoneNumberInput(
                                    phoneNumber = it.phoneNumber,
                                    sealedValue = SealedAttributeTransformer.fromEntityToGraphQL(it.sealedValue),
                                )
                            },
                        // Omitted when unset so that the block covers every phone number.
                        phoneNumberId = Optional.presentIfNotNull(request.phoneNumberId),
                    ),
                )
            if (mutationResponse.hasErrors()) {
                logger.error("errors = ${mutationResponse.errors.toLogSummary()}")
                throw ErrorTransformer.interpretBlockedPhoneNumberError(mutationResponse.errors.first())
            }
            val result = mutationResponse.data?.blockPhoneNumbers
            result?.let {
                return BlockedPhoneNumberBatchResultTransformer.fromGraphQLToEntity(
                    succeededIds = it.succeededIds,
                    failedIds = it.failedIds,
                )
            }
            logger.error("no batch result returned")
            throw BlockedPhoneNumberException.FailedException(
                StringConstants.NO_BATCH_RESULT_ERROR_MSG,
            )
        } catch (e: Throwable) {
            logger.error("unexpected error $e")
            when (e) {
                is NotAuthorizedException ->
                    throw BlockedPhoneNumberException.AuthenticationException(cause = e)
                else -> throw ErrorTransformer.interpretBlockedPhoneNumberException(e)
            }
        }
    }

    override suspend fun unblock(ids: List<String>): BlockedPhoneNumberBatchResultEntity {
        logger.debug("unblockPhoneNumbers count: ${ids.size}")
        try {
            val mutationResponse =
                apiClient.unblockPhoneNumbersMutation(
                    UnblockPhoneNumbersInput(ids = ids),
                )
            if (mutationResponse.hasErrors()) {
                logger.error("errors = ${mutationResponse.errors.toLogSummary()}")
                throw ErrorTransformer.interpretBlockedPhoneNumberError(mutationResponse.errors.first())
            }
            val result = mutationResponse.data?.unblockPhoneNumbers
            result?.let {
                return BlockedPhoneNumberBatchResultTransformer.fromGraphQLToEntity(
                    succeededIds = it.succeededIds,
                    failedIds = it.failedIds,
                )
            }
            logger.error("no batch result returned")
            throw BlockedPhoneNumberException.FailedException(
                StringConstants.NO_BATCH_RESULT_ERROR_MSG,
            )
        } catch (e: Throwable) {
            logger.error("unexpected error $e")
            when (e) {
                is NotAuthorizedException ->
                    throw BlockedPhoneNumberException.AuthenticationException(cause = e)
                else -> throw ErrorTransformer.interpretBlockedPhoneNumberException(e)
            }
        }
    }

    override suspend fun list(input: ListBlockedPhoneNumbersInputEntity): ListBlockedPhoneNumbersOutput {
        logger.debug("listBlockedPhoneNumbers phoneNumberId: ${input.phoneNumberId}")
        // Omit the optional fields the caller left unset so the service applies its defaults.
        val queryInput =
            ListBlockedPhoneNumbersInputGraphQL(
                phoneNumberId = Optional.presentIfNotNull(input.phoneNumberId),
                limit = Optional.presentIfNotNull(input.limit),
                nextToken = Optional.presentIfNotNull(input.nextToken),
            )
        try {
            val queryResponse = apiClient.listBlockedPhoneNumbersQuery(queryInput)
            if (queryResponse.hasErrors()) {
                logger.error("errors = ${queryResponse.errors.toLogSummary()}")
                throw ErrorTransformer.interpretBlockedPhoneNumberError(queryResponse.errors.first())
            }
            queryResponse.data?.let { data ->
                val page = data.listBlockedPhoneNumbers
                return ListBlockedPhoneNumbersOutput(
                    items = page.items.map { BlockedPhoneNumberTransformer.fromGraphQLToSealedEntity(it.blockedPhoneNumber) },
                    nextToken = page.nextToken,
                )
            }
            logger.error("no blocked phone numbers returned")
            throw BlockedPhoneNumberException.FailedException(
                StringConstants.NO_BLOCKED_PHONE_NUMBERS_ERROR_MSG,
            )
        } catch (e: Throwable) {
            logger.error("unexpected error $e")
            when (e) {
                is NotAuthorizedException ->
                    throw BlockedPhoneNumberException.AuthenticationException(cause = e)
                else -> throw ErrorTransformer.interpretBlockedPhoneNumberException(e)
            }
        }
    }
}
