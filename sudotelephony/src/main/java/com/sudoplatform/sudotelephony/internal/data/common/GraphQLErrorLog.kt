/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.data.common

import com.amplifyframework.api.graphql.GraphQLResponse
import com.sudoplatform.sudouser.exceptions.HTTP_STATUS_CODE_KEY

/**
 * The error type and HTTP status of each GraphQL error, for logging.
 *
 * An error's message, path and other extensions are left out: the service can echo request data
 * in them, such as phone numbers, paging tokens or ownership proofs.
 *
 * @return For example `[InvalidArgumentError (HTTP 400)]`. An error without an error type is
 *  listed as `UnknownError`.
 */
internal fun List<GraphQLResponse.Error>.toLogSummary(): String =
    joinToString(prefix = "[", postfix = "]") { error ->
        val type = error.extensions?.get(StringConstants.ERROR_TYPE)?.toString() ?: "UnknownError"
        val httpStatusCode = error.extensions?.get(HTTP_STATUS_CODE_KEY)
        if (httpStatusCode == null) type else "$type (HTTP $httpStatusCode)"
    }
