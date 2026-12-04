/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.keys

import com.sudoplatform.sudotelephony.internal.domain.entities.common.SymmetricSealingAlgorithmEntity
import com.sudoplatform.sudotelephony.keys.DeviceKeyManager.DeviceKeyManagerException

/**
 * Adds the telephony service's key ring and key pair operations, and the user's symmetric key,
 * to the local key store.
 */
internal interface ServiceKeyManager : DeviceKeyManager {
    /**
     * Returns the key ring id associated with the owner's service.
     *
     * @return The identifier of the key ring associated with the owner's service.
     * @throws [DeviceKeyManagerException.UserIdNotFoundException] if the user id cannot be found.
     */
    @Throws(DeviceKeyManagerException::class)
    fun getKeyRingId(): String

    /**
     * Returns the [KeyPair] with the identifier [id] if it exists.
     *
     * @param id [String] Identifier of the [KeyPair] to retrieve.
     * @return The [KeyPair] with the identifier [id], or `null` if it does not exist.
     * @throws [DeviceKeyManagerException.KeyOperationFailedException] if the key operation fails.
     */
    @Throws(DeviceKeyManagerException::class)
    fun getKeyPairWithId(id: String): KeyPair?

    /**
     * Generates and stores a new [KeyPair].
     *
     * @return The generated [KeyPair].
     * @throws [DeviceKeyManagerException.KeyGenerationException] if unable to generate the [KeyPair].
     */
    @Throws(DeviceKeyManagerException::class)
    fun generateKeyPair(): KeyPair

    /**
     * Returns the single [KeyPair] shared by every phone number provisioned while the client
     * enforces a singleton key pair. Never creates it; see [createSingletonKeyPairIfAbsent].
     *
     * @return The singleton [KeyPair], or `null` if none has been recorded or its private key is
     *  not on this device.
     * @throws [DeviceKeyManagerException.KeyOperationFailedException] if the key store holds the
     *  singleton's private key but not its public key, or the key pair cannot be read.
     */
    @Throws(DeviceKeyManagerException::class)
    fun getSingletonKeyPair(): KeyPair?

    /**
     * Returns the singleton [KeyPair], creating it if this device does not have it.
     *
     * The singleton key pair's identifier is recorded in the key store, so it is carried by
     * [exportKeys] and [importKeys] and cleared by [removeAllKeys]. If an identifier is recorded
     * but its private key is missing, a new singleton key pair replaces it.
     *
     * @return The singleton [KeyPair], and whether it had to be created.
     * @throws [DeviceKeyManagerException.KeyOperationFailedException] if the key store holds the
     *  singleton's private key but not its public key, or the key pair cannot be read or
     *  recorded.
     * @throws [DeviceKeyManagerException.KeyGenerationException] if the key pair cannot be
     *  generated.
     */
    @Throws(DeviceKeyManagerException::class)
    fun createSingletonKeyPairIfAbsent(): SingletonKeyPairResult

    /**
     * Removes the key pair with the identifier [keyId], unless it is the singleton key pair,
     * which other phone numbers may still be sealed to.
     *
     * Removing a key pair that does not exist succeeds.
     *
     * @param keyId [String] Identifier of the key pair to remove.
     * @throws [DeviceKeyManagerException.KeyOperationFailedException] if the removal fails.
     */
    @Throws(DeviceKeyManagerException::class)
    fun removeKeyPair(keyId: String)

    /**
     * Returns the identifier of the user's current symmetric key. Never creates it; see
     * [getOrCreateSymmetricKey].
     *
     * @return The key's identifier, or `null` if none is recorded or the recorded key is not on
     *  this device.
     * @throws [DeviceKeyManagerException.KeyOperationFailedException] if the key store cannot
     *  be read.
     */
    @Throws(DeviceKeyManagerException::class)
    fun getCurrentSymmetricKeyId(): String?

    /**
     * Returns the user's symmetric key, creating it first if this device does not have it.
     *
     * The key's identifier is recorded in the key store, so [exportKeys] and [importKeys]
     * carry it and [removeAllKeys] clears it. If the recorded key is missing, a new key
     * replaces it, and the replacement is logged as an error.
     *
     * @return The key's identifier, and whether it had to be created.
     * @throws [DeviceKeyManagerException.KeyOperationFailedException] if the key store cannot
     *  be read or the key's identifier cannot be recorded.
     * @throws [DeviceKeyManagerException.KeyGenerationException] if the key cannot be
     *  generated.
     */
    @Throws(DeviceKeyManagerException::class)
    fun getOrCreateSymmetricKey(): SymmetricKeyResult

    /**
     * Returns true if this device holds the symmetric key with the identifier [keyId].
     *
     * @param keyId [String] Identifier of the symmetric key.
     * @return True if the symmetric key is held on this device.
     * @throws [DeviceKeyManagerException.KeyOperationFailedException] if the key store cannot
     *  be read.
     */
    @Throws(DeviceKeyManagerException::class)
    fun symmetricKeyExists(keyId: String): Boolean

    /**
     * Seals [plainText] with the symmetric key [keyId], using a new random IV.
     *
     * @param keyId [String] Identifier of the symmetric key.
     * @param plainText [String] The string to seal.
     * @param algorithm [SymmetricSealingAlgorithmEntity] The symmetric algorithm to seal with.
     * @return The Base64 encoded sealed value: the IV followed by the ciphertext.
     * @throws [DeviceKeyManagerException.KeyOperationFailedException] if the value cannot be
     *  sealed, for example because the key is not on this device.
     */
    @Throws(DeviceKeyManagerException::class)
    fun sealStringWithSymmetricKeyId(
        keyId: String,
        plainText: String,
        algorithm: SymmetricSealingAlgorithmEntity,
    ): String

    /**
     * Unseals a value sealed by [sealStringWithSymmetricKeyId], on this or any other
     * platform's SDK.
     *
     * @param keyId [String] Identifier of the symmetric key that sealed the value.
     * @param sealed [String] The Base64 encoded sealed value.
     * @param algorithm [SymmetricSealingAlgorithmEntity] The symmetric algorithm the value was
     *  sealed with.
     * @return The unsealed UTF-8 string.
     * @throws [DeviceKeyManagerException.DecryptionException] if the value is not Base64, is
     *  too short to hold an IV and a ciphertext, cannot be decrypted, or is not UTF-8.
     */
    @Throws(DeviceKeyManagerException::class)
    fun unsealStringWithSymmetricKeyId(
        keyId: String,
        sealed: String,
        algorithm: SymmetricSealingAlgorithmEntity,
    ): String
}

/**
 * The singleton key pair, and whether [ServiceKeyManager.createSingletonKeyPairIfAbsent] had to
 * create it.
 */
internal data class SingletonKeyPairResult(
    val keyPair: KeyPair,
    val created: Boolean,
)

/**
 * The outcome of [ServiceKeyManager.getOrCreateSymmetricKey].
 *
 * @property keyId [String] Identifier of the user's current symmetric key.
 * @property created [Boolean] Whether the symmetric key had to be created.
 */
internal data class SymmetricKeyResult(
    val keyId: String,
    val created: Boolean,
)
