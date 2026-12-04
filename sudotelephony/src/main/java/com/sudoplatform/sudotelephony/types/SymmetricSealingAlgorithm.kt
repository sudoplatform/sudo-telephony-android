/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.types

/**
 * Symmetric algorithm the user's symmetric key seals values with, such as the numbers passed
 * to [com.sudoplatform.sudotelephony.SudoTelephonyClient.blockPhoneNumbers]. Set it with
 * [com.sudoplatform.sudotelephony.SudoTelephonyClient.Builder.setSymmetricSealingAlgorithm].
 * The default is [AES_GCM_NO_PADDING]; [AES_CBC_PKCS7_PADDING] is also supported.
 * Each value is sealed with a new random IV.
 *
 * The algorithm is recorded on each sealed value, and values are unsealed with the algorithm
 * recorded on them. Changing the algorithm therefore only affects values sealed afterwards.
 *
 * @property algorithmName [String] The algorithm's name as recorded on each sealed value.
 */
enum class SymmetricSealingAlgorithm(
    val algorithmName: String,
) {
    /** AES-GCM with a 12-byte random IV. The default. */
    AES_GCM_NO_PADDING("AES/GCM/NoPadding"),

    /** AES-CBC with PKCS#7 padding and a 16-byte random IV. */
    AES_CBC_PKCS7_PADDING("AES/CBC/PKCS7Padding"),
}
