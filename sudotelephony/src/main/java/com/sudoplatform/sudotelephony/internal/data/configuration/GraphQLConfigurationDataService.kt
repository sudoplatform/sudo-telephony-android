/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.data.configuration

import com.amazonaws.services.cognitoidentity.model.NotAuthorizedException
import com.sudoplatform.sudologging.Logger
import com.sudoplatform.sudotelephony.SudoTelephonyClient.ConfigurationDataException
import com.sudoplatform.sudotelephony.api.ApiClient
import com.sudoplatform.sudotelephony.internal.data.common.StringConstants
import com.sudoplatform.sudotelephony.internal.data.common.toLogSummary
import com.sudoplatform.sudotelephony.internal.data.common.transformers.ErrorTransformer
import com.sudoplatform.sudotelephony.internal.data.configuration.transformers.ConfigurationDataTransformer
import com.sudoplatform.sudotelephony.internal.domain.entities.configuration.ConfigurationDataEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.configuration.ConfigurationDataService

/**
 * Implementation of [ConfigurationDataService] backed by the GraphQL API.
 *
 * @property apiClient [ApiClient] The GraphQL API client for executing queries.
 * @property logger [Logger] Logger for logging debug and error messages.
 */
internal class GraphQLConfigurationDataService(
    private val apiClient: ApiClient,
    private val logger: Logger,
) : ConfigurationDataService {
    override suspend fun getConfigurationData(): ConfigurationDataEntity {
        logger.debug("getTelephonyConfig")

        try {
            val queryResponse = apiClient.getTelephonyConfigQuery()

            if (queryResponse.hasErrors()) {
                logger.error("errors = ${queryResponse.errors.toLogSummary()}")
                throw ErrorTransformer.interpretConfigurationDataError(queryResponse.errors.first())
            }

            queryResponse.data?.let {
                val configurationData = ConfigurationDataTransformer.fromGraphQLToEntity(it.getTelephonyConfig.telephonyConfigurationData)
                validateBatchLimits(configurationData)
                return configurationData
            }
            logger.error("no configuration data returned")
            throw ConfigurationDataException.FailedException(
                StringConstants.NO_CONFIGURATION_DATA_ERROR_MSG,
            )
        } catch (e: Throwable) {
            logger.error("unexpected error $e")
            when (e) {
                is NotAuthorizedException ->
                    throw ConfigurationDataException.AuthenticationException(cause = e)
                else -> throw ErrorTransformer.interpretConfigurationDataException(e)
            }
        }
    }

    /**
     * Check that every batch limit in [configurationData] is a positive integer, since a batch
     * operation cannot split its input into requests of a smaller size.
     *
     * @param configurationData [ConfigurationDataEntity] The configuration the service returned.
     * @throws ConfigurationDataException.FailedException if a batch limit is less than 1.
     */
    private fun validateBatchLimits(configurationData: ConfigurationDataEntity) {
        val batchLimits =
            listOf(
                "blockPhoneNumbersLimit" to configurationData.blockPhoneNumbersLimit,
                "unblockPhoneNumbersLimit" to configurationData.unblockPhoneNumbersLimit,
                "deletePhoneMessagesLimit" to configurationData.deletePhoneMessagesLimit,
                "updatePhoneMessagesLimit" to configurationData.updatePhoneMessagesLimit,
            )
        batchLimits.firstOrNull { (_, value) -> value < 1 }?.let { (name, value) ->
            logger.error("invalid $name $value")
            throw ConfigurationDataException.FailedException(
                "The service returned $name $value, which is not a positive integer",
            )
        }
    }
}
