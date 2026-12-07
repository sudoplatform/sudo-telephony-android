/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.keys

import com.amazonaws.util.Base64
import com.sudoplatform.sudokeymanager.KeyManagerException
import com.sudoplatform.sudokeymanager.KeyManagerInterface
import com.sudoplatform.sudologging.Logger
import com.sudoplatform.sudotelephony.internal.domain.entities.common.SymmetricSealingAlgorithmEntity
import com.sudoplatform.sudouser.SudoUserClient
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.UUID

/**
 * Manages the lifecycle of key pairs associated with the telephony service, and of the user's
 * symmetric key.
 *
 * @property keyRingServiceName [String] Namespace the key ring identifier is derived from.
 * @property userClient [SudoUserClient] Resolves the signed-in user's identifier.
 * @property keyManager [KeyManagerInterface] The platform key store.
 * @property logger [Logger] Errors and diagnostic information are logged here.
 */
internal class DefaultServiceKeyManager(
    private val keyRingServiceName: String,
    private val userClient: SudoUserClient,
    private val keyManager: KeyManagerInterface,
    private val logger: Logger,
) : DefaultDeviceKeyManager(keyManager, logger),
    ServiceKeyManager {
    companion object {
        /** Name of the key store password whose value is the singleton key pair's identifier. */
        internal const val SINGLETON_KEY_ID_NAME = "singleton-key-id"

        /**
         * Name of the key store password whose value is the identifier of the user's current
         * symmetric key. It is stored as a password so that key export and import carry it
         * with the key. Matches the name the other platforms' SDKs use.
         */
        internal const val SYMMETRIC_KEY_ID_NAME = "telephony-symmetric-key-id"
    }

    /** Guards reading and changing the singleton key pair and its recorded identifier. */
    private val singletonLock = Any()

    /**
     * Guards changing the user's symmetric key and its recorded identifier, so concurrent
     * calls cannot each create a symmetric key.
     */
    private val symmetricKeyLock = Any()

    @Throws(DeviceKeyManager.DeviceKeyManagerException.UserIdNotFoundException::class)
    override fun getKeyRingId(): String {
        try {
            val userId =
                userClient.getSubject()
                    ?: throw DeviceKeyManager.DeviceKeyManagerException.UserIdNotFoundException(
                        "UserId not found",
                    )
            return "$keyRingServiceName.$userId"
        } catch (e: Exception) {
            throw DeviceKeyManager.DeviceKeyManagerException.UserIdNotFoundException(
                "UserId could not be accessed",
                e,
            )
        }
    }

    override fun getKeyPairWithId(id: String): KeyPair? {
        try {
            val publicKey = keyManager.getPublicKeyData(id) ?: return null
            val privateKey = keyManager.getPrivateKeyData(id) ?: return null
            return KeyPair(
                keyId = id,
                keyRingId = getKeyRingId(),
                publicKey = publicKey,
                privateKey = privateKey,
            )
        } catch (e: KeyManagerException) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.KeyOperationFailedException(
                "KeyManager exception",
                e,
            )
        }
    }

    @Throws(DeviceKeyManager.DeviceKeyManagerException::class)
    override fun generateKeyPair(): KeyPair {
        val keyId = UUID.randomUUID().toString()
        try {
            keyManager.generateKeyPair(keyId, true)

            val publicKey = keyManager.getPublicKeyData(keyId)
            val privateKey = keyManager.getPrivateKeyData(keyId)
            return KeyPair(
                keyId = keyId,
                keyRingId = getKeyRingId(),
                publicKey = publicKey!!,
                privateKey = privateKey!!,
            )
        } catch (e: Exception) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.KeyGenerationException(
                "Failed to generate key pair",
                e,
            )
        }
    }

    @Throws(DeviceKeyManager.DeviceKeyManagerException::class)
    override fun getSingletonKeyPair(): KeyPair? =
        synchronized(singletonLock) {
            singletonKeyId()?.let { readSingletonKeyPair(it) }
        }

    @Throws(DeviceKeyManager.DeviceKeyManagerException::class)
    override fun createSingletonKeyPairIfAbsent(): SingletonKeyPairResult =
        synchronized(singletonLock) {
            val recordedKeyId = singletonKeyId()
            recordedKeyId?.let { readSingletonKeyPair(it) }?.let {
                return SingletonKeyPairResult(keyPair = it, created = false)
            }

            // Generated before its identifier is recorded, so the record never names a key
            // pair that does not exist.
            val keyPair = generateKeyPair()
            try {
                recordSingletonKeyId(keyPair.keyId)
            } catch (e: DeviceKeyManager.DeviceKeyManagerException) {
                try {
                    keyManager.deleteKeyPair(keyPair.keyId)
                } catch (deleteError: Exception) {
                    logger.warning("Couldn't delete key pair ${keyPair.keyId} after failing to record it: $deleteError")
                }
                throw e
            }

            if (recordedKeyId != null) {
                reportReplacedSingletonKeyPair(missingKeyId = recordedKeyId, replacementKeyId = keyPair.keyId)
            } else {
                logger.info("Created singleton key pair ${keyPair.keyId}")
            }
            SingletonKeyPairResult(keyPair = keyPair, created = true)
        }

    @Throws(DeviceKeyManager.DeviceKeyManagerException::class)
    override fun removeKeyPair(keyId: String) {
        synchronized(singletonLock) {
            if (keyId == singletonKeyId()) {
                return
            }
            try {
                keyManager.deleteKeyPair(keyId)
            } catch (e: Exception) {
                logger.error("error $e")
                throw DeviceKeyManager.DeviceKeyManagerException.KeyOperationFailedException(
                    "Failed to remove key pair",
                    e,
                )
            }
        }
    }

    @Throws(DeviceKeyManager.DeviceKeyManagerException::class)
    override fun getCurrentSymmetricKeyId(): String? = symmetricKeyId()?.takeIf { symmetricKeyExists(it) }

    @Throws(DeviceKeyManager.DeviceKeyManagerException::class)
    override fun getOrCreateSymmetricKey(): SymmetricKeyResult =
        synchronized(symmetricKeyLock) {
            getCurrentSymmetricKeyId()?.let {
                return SymmetricKeyResult(keyId = it, created = false)
            }
            // No symmetric key yet, or the recorded key is missing: start a new one. Generated
            // before its identifier is recorded, so the record never names a key that does not
            // exist.
            val missingKeyId = symmetricKeyId()
            val keyId = UUID.randomUUID().toString()
            try {
                keyManager.generateSymmetricKey(keyId)
            } catch (e: Exception) {
                logger.error("error $e")
                throw DeviceKeyManager.DeviceKeyManagerException.KeyGenerationException(
                    "Failed to generate symmetric key",
                    e,
                )
            }
            try {
                recordSymmetricKeyId(keyId)
            } catch (e: DeviceKeyManager.DeviceKeyManagerException) {
                try {
                    keyManager.deleteSymmetricKey(keyId)
                } catch (deleteError: Exception) {
                    logger.warning("Couldn't delete symmetric key $keyId after failing to record it: $deleteError")
                }
                throw e
            }
            if (missingKeyId != null) {
                reportReplacedSymmetricKey(missingKeyId = missingKeyId, replacementKeyId = keyId)
            } else {
                logger.info("Created symmetric key $keyId")
            }
            SymmetricKeyResult(keyId = keyId, created = true)
        }

    @Throws(DeviceKeyManager.DeviceKeyManagerException::class)
    override fun symmetricKeyExists(keyId: String): Boolean {
        try {
            return keyManager.getSymmetricKeyData(keyId) != null
        } catch (e: KeyManagerException) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.KeyOperationFailedException(
                "KeyManager exception",
                e,
            )
        }
    }

    @Throws(DeviceKeyManager.DeviceKeyManagerException::class)
    override fun sealStringWithSymmetricKeyId(
        keyId: String,
        plainText: String,
        algorithm: SymmetricSealingAlgorithmEntity,
    ): String {
        try {
            // Always a new random IV, so equal values never seal to equal output.
            val iv = keyManager.createRandomData(algorithm.ivSize)
            val ciphertext =
                keyManager.encryptWithSymmetricKey(
                    keyId,
                    plainText.toByteArray(Charsets.UTF_8),
                    iv,
                    keyManagerAlgorithm(algorithm),
                )
            return Base64.encodeAsString(*(iv + ciphertext))
        } catch (e: Exception) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.KeyOperationFailedException(
                "Failed to seal with symmetric key",
                e,
            )
        }
    }

    @Throws(DeviceKeyManager.DeviceKeyManagerException::class)
    override fun unsealStringWithSymmetricKeyId(
        keyId: String,
        sealed: String,
        algorithm: SymmetricSealingAlgorithmEntity,
    ): String {
        val sealedBytes =
            try {
                Base64.decode(sealed)
            } catch (e: Exception) {
                throw DeviceKeyManager.DeviceKeyManagerException.DecryptionException(
                    "Sealed value is not Base64",
                    e,
                )
            }
        if (sealedBytes.size < algorithm.ivSize + algorithm.minimumCiphertextSize) {
            throw DeviceKeyManager.DeviceKeyManagerException.DecryptionException(
                "Sealed value is ${sealedBytes.size} bytes, which cannot hold an IV and a ciphertext",
            )
        }
        val iv = sealedBytes.copyOfRange(0, algorithm.ivSize)
        val encryptedData = sealedBytes.copyOfRange(algorithm.ivSize, sealedBytes.size)
        val unsealed =
            try {
                keyManager.decryptWithSymmetricKey(keyId, encryptedData, iv, keyManagerAlgorithm(algorithm))
            } catch (e: Exception) {
                logger.error("error $e")
                throw DeviceKeyManager.DeviceKeyManagerException.DecryptionException(
                    "Failed to unseal with symmetric key",
                    e,
                )
            }
        try {
            return Charsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(unsealed))
                .toString()
        } catch (e: CharacterCodingException) {
            throw DeviceKeyManager.DeviceKeyManagerException.DecryptionException(
                "Unsealed value is not UTF-8",
                e,
            )
        }
    }

    /**
     * The key archive leaves public keys out, but the key store regenerates the public key of
     * each private key it imports, so the singleton key pair is whole again afterwards.
     *
     * Import replaces the singleton key pair's and the symmetric key's records along with
     * every key. The singleton lock is taken first; nothing takes them in the other order.
     */
    override fun importKeys(archiveData: ByteArray) {
        synchronized(singletonLock) {
            synchronized(symmetricKeyLock) {
                super.importKeys(archiveData)
            }
        }
    }

    override fun importKeys(
        archiveData: ByteArray,
        password: String,
    ) {
        synchronized(singletonLock) {
            super.importKeys(archiveData, password)
        }
    }

    /**
     * The recorded singleton key pair, or `null` if its private key is not on this device.
     *
     * @throws DeviceKeyManager.DeviceKeyManagerException.KeyOperationFailedException if the
     *  private key is present without its public key. Replacing the key pair then would split
     *  numbers across two singleton key pairs.
     */
    private fun readSingletonKeyPair(keyId: String): KeyPair? {
        getKeyPairWithId(keyId)?.let { return it }
        if (privateKeyExists(keyId)) {
            val message = "Singleton key pair $keyId has a private key but no public key"
            logger.error(message)
            throw DeviceKeyManager.DeviceKeyManagerException.KeyOperationFailedException(message)
        }
        return null
    }

    /** The identifier of the singleton key pair, or `null` if none has been recorded. */
    private fun singletonKeyId(): String? {
        try {
            return keyManager
                .getPassword(SINGLETON_KEY_ID_NAME)
                ?.toString(Charsets.UTF_8)
                ?.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.KeyOperationFailedException(
                "Failed to read the singleton key pair identifier",
                e,
            )
        }
    }

    private fun recordSingletonKeyId(keyId: String) {
        try {
            keyManager.deletePassword(SINGLETON_KEY_ID_NAME)
            keyManager.addPassword(keyId.toByteArray(Charsets.UTF_8), SINGLETON_KEY_ID_NAME)
        } catch (e: Exception) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.KeyOperationFailedException(
                "Failed to record the singleton key pair identifier",
                e,
            )
        }
    }

    /**
     * Logs, and outputs to the log driver as an error, that the singleton key pair's private
     * key was missing and a new singleton key pair replaced it. Numbers sealed to the missing
     * key cannot be read on this device until a key archive containing it is imported.
     */
    private fun reportReplacedSingletonKeyPair(
        missingKeyId: String,
        replacementKeyId: String,
    ) {
        val message =
            "Singleton key pair $missingKeyId has no private key on this device; replaced it with $replacementKeyId. " +
                "Numbers sealed to $missingKeyId can't be read here until a key archive containing it is imported."
        logger.error(message)
        logger.outputError(
            Error(message),
            mapOf("missingKeyId" to missingKeyId, "replacementKeyId" to replacementKeyId),
        )
    }

    /** The identifier of the user's symmetric key, or `null` if none has been recorded. */
    private fun symmetricKeyId(): String? {
        try {
            return keyManager
                .getPassword(SYMMETRIC_KEY_ID_NAME)
                ?.toString(Charsets.UTF_8)
                ?.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.KeyOperationFailedException(
                "Failed to read the symmetric key identifier",
                e,
            )
        }
    }

    private fun recordSymmetricKeyId(keyId: String) {
        try {
            keyManager.deletePassword(SYMMETRIC_KEY_ID_NAME)
            keyManager.addPassword(keyId.toByteArray(Charsets.UTF_8), SYMMETRIC_KEY_ID_NAME)
        } catch (e: Exception) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.KeyOperationFailedException(
                "Failed to record the symmetric key identifier",
                e,
            )
        }
    }

    /**
     * Logs, and outputs to the log driver as an error, that the user's symmetric key was
     * missing and a new symmetric key replaced it. Values sealed with the missing key cannot be
     * read on this device until a key archive containing it is imported.
     */
    private fun reportReplacedSymmetricKey(
        missingKeyId: String,
        replacementKeyId: String,
    ) {
        val message =
            "Symmetric key $missingKeyId is not on this device; replaced it with $replacementKeyId. " +
                "Values sealed with $missingKeyId can't be read here until a key archive containing it is imported."
        logger.error(message)
        logger.outputError(
            Error(message),
            mapOf("missingKeyId" to missingKeyId, "replacementKeyId" to replacementKeyId),
        )
    }

    /** The key store's algorithm for [algorithm]. */
    private fun keyManagerAlgorithm(algorithm: SymmetricSealingAlgorithmEntity): KeyManagerInterface.SymmetricEncryptionAlgorithm =
        when (algorithm) {
            SymmetricSealingAlgorithmEntity.AES_GCM_NO_PADDING -> KeyManagerInterface.SymmetricEncryptionAlgorithm.AES_GCM_256
            SymmetricSealingAlgorithmEntity.AES_CBC_PKCS7_PADDING -> KeyManagerInterface.SymmetricEncryptionAlgorithm.AES_CBC_PKCS7_256
        }
}
