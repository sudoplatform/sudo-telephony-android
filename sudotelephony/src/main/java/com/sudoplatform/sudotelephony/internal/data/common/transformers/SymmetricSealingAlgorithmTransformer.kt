/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.data.common.transformers

import com.sudoplatform.sudotelephony.internal.domain.entities.common.SymmetricSealingAlgorithmEntity
import com.sudoplatform.sudotelephony.types.SymmetricSealingAlgorithm

/**
 * Transformer responsible for transforming a symmetric sealing algorithm between the public
 * [SymmetricSealingAlgorithm] type and the entity type used in business logic.
 */
internal object SymmetricSealingAlgorithmTransformer {
    /**
     * Transform the public [algorithm] to its [SymmetricSealingAlgorithmEntity].
     *
     * @param algorithm [SymmetricSealingAlgorithm] The algorithm the client was configured with.
     * @return The matching [SymmetricSealingAlgorithmEntity].
     */
    fun fromApiToEntity(algorithm: SymmetricSealingAlgorithm): SymmetricSealingAlgorithmEntity =
        when (algorithm) {
            SymmetricSealingAlgorithm.AES_GCM_NO_PADDING -> SymmetricSealingAlgorithmEntity.AES_GCM_NO_PADDING
            SymmetricSealingAlgorithm.AES_CBC_PKCS7_PADDING -> SymmetricSealingAlgorithmEntity.AES_CBC_PKCS7_PADDING
        }
}
