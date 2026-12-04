/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.domain.entities.common

/**
 * Core entity representation of a symmetric algorithm the user's symmetric key seals values
 * with.
 *
 * A sealed value is the random IV followed by the ciphertext, Base64 encoded.
 *
 * @property algorithmName [String] The algorithm's name as recorded on each sealed value. It
 *  matches the name the other platforms' SDKs record.
 * @property ivSize [Int] Size, in bytes, of the random IV at the start of a sealed value.
 * @property minimumCiphertextSize [Int] Smallest ciphertext, in bytes, the algorithm can
 *  produce after the IV: the AES-GCM tag, or one padded AES-CBC block.
 */
internal enum class SymmetricSealingAlgorithmEntity(
    val algorithmName: String,
    val ivSize: Int,
    val minimumCiphertextSize: Int,
) {
    /** AES-GCM. The ciphertext ends with its 16-byte authentication tag. */
    AES_GCM_NO_PADDING("AES/GCM/NoPadding", 12, 16),

    /** AES-CBC with PKCS#7 padding. */
    AES_CBC_PKCS7_PADDING("AES/CBC/PKCS7Padding", 16, 16),
    ;

    companion object {
        /**
         * The algorithm recorded on a sealed value as [name].
         *
         * @param name [String] The algorithm name recorded on the sealed value.
         * @return The matching algorithm, or `null` if [name] is not a supported symmetric
         *  algorithm.
         */
        fun fromAlgorithmName(name: String): SymmetricSealingAlgorithmEntity? = entries.firstOrNull { it.algorithmName == name }
    }
}
