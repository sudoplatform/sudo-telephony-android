/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.domain.entities.common

/**
 * Core entity representation of a value sealed by the client.
 *
 * @property algorithm [String] The algorithm and payload format used to seal the value, for
 *  example `AES/GCM/NoPadding`.
 * @property keyId [String] ID of the key that sealed the value.
 * @property plainTextType [String] Data type of the plaintext, for example `string`.
 * @property base64EncodedSealedData [String] The sealed value, Base64 encoded.
 */
internal data class SealedAttributeEntity(
    val algorithm: String,
    val keyId: String,
    val plainTextType: String,
    val base64EncodedSealedData: String,
)
