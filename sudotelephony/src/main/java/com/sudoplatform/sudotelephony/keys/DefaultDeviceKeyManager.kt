/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.keys

import com.sudoplatform.sudokeymanager.KeyManagerException
import com.sudoplatform.sudokeymanager.KeyManagerInterface
import com.sudoplatform.sudokeymanager.KeyType
import com.sudoplatform.sudokeymanager.SecureKeyArchive
import com.sudoplatform.sudokeymanager.SecureKeyArchiveException
import com.sudoplatform.sudokeymanager.SecureKeyArchiveInterface
import com.sudoplatform.sudologging.Logger
import com.sudoplatform.sudouser.PublicKey

/**
 * Default [DeviceKeyManager] backed by the platform key manager, which stores keys in the
 * Android key store.
 *
 * @property keyManager [KeyManagerInterface] The platform key store.
 * @property logger [Logger] Errors and diagnostic information are logged here.
 */
internal open class DefaultDeviceKeyManager(
    private val keyManager: KeyManagerInterface,
    private val logger: Logger,
) : DeviceKeyManager {
    private companion object {
        /**
         * Reasons [SecureKeyArchive.unarchive] gives when a password-protected archive cannot be
         * decrypted with the password supplied.
         */
        val WRONG_PASSWORD_REASONS =
            setOf(
                SecureKeyArchiveException.INVALID_PASSWORD,
                SecureKeyArchiveException.MALFORMED_KEYSET_DATA,
                SecureKeyArchiveException.MALFORMED_ARCHIVEDATA,
            )
    }

    override fun getPublicKeyWithId(keyId: String): PublicKey? {
        try {
            val publicKey = keyManager.getPublicKey(keyId) ?: return null
            return PublicKey(keyId, publicKey.encoded)
        } catch (e: KeyManagerException) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.KeyOperationFailedException(
                "KeyManager exception",
                e,
            )
        }
    }

    override fun privateKeyExists(keyId: String): Boolean {
        try {
            return keyManager.getPrivateKeyData(keyId) != null
        } catch (e: KeyManagerException) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.KeyOperationFailedException(
                "KeyManager exception",
                e,
            )
        }
    }

    override fun decryptWithKeyPairId(
        data: ByteArray,
        keyId: String,
        algorithm: KeyManagerInterface.PublicKeyEncryptionAlgorithm,
    ): ByteArray {
        try {
            return keyManager.decryptWithPrivateKey(keyId, data, algorithm)
        } catch (e: KeyManagerException) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.DecryptionException(
                "Failed to decrypt with key pair",
                e,
            )
        }
    }

    override fun decryptWithSymmetricKey(
        key: ByteArray,
        data: ByteArray,
        iv: ByteArray,
        algorithm: KeyManagerInterface.SymmetricEncryptionAlgorithm,
    ): ByteArray {
        try {
            return keyManager.decryptWithSymmetricKey(key, data, iv, algorithm)
        } catch (e: KeyManagerException) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.DecryptionException(
                "Failed to decrypt with symmetric key",
                e,
            )
        }
    }

    override fun importKeys(archiveData: ByteArray) {
        importKeys(archiveData) { it.unarchive() }
    }

    override fun importKeys(
        archiveData: ByteArray,
        password: String,
    ) {
        importKeys(archiveData) { archive ->
            try {
                archive.unarchive(password)
            } catch (e: SecureKeyArchiveException) {
                // A wrong password fails either when deriving the key or when the decrypted
                // payload turns out not to be a key set, depending on the bytes it produces.
                if (e.reason in WRONG_PASSWORD_REASONS) {
                    logger.error("error $e")
                    throw DeviceKeyManager.DeviceKeyManagerException.InvalidPasswordException(
                        "Failed to decrypt the key archive",
                        e,
                    )
                }
                throw e
            }
        }
    }

    /**
     * Read [archiveData] with [unarchive], then replace the store's keys with the archive's.
     *
     * saveKeys removes the existing keys itself, once the archive is known to hold keys for this
     * namespace, so a failure in [unarchive] leaves the store untouched.
     */
    private fun importKeys(
        archiveData: ByteArray,
        unarchive: (SecureKeyArchiveInterface) -> Unit,
    ) {
        try {
            val archive = SecureKeyArchive.getInstanceV3(archiveData, keyManager)
            unarchive(archive)
            archive.saveKeys()
        } catch (e: DeviceKeyManager.DeviceKeyManagerException) {
            throw e
        } catch (e: Exception) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.SecureKeyArchiveException(
                "Failed to import keys",
                e,
            )
        }
    }

    override fun exportKeys(): ByteArray = exportKeys { it.archive() }

    override fun exportKeys(password: String): ByteArray = exportKeys { it.archive(password) }

    /** Load the store's keys, leaving out public keys, and write them with [archive]. */
    private fun exportKeys(archive: (SecureKeyArchiveInterface) -> ByteArray): ByteArray {
        try {
            val keyArchive = SecureKeyArchive.getInstanceV3(keyManager)
            keyArchive.excludedKeyTypes = mutableSetOf(KeyType.PUBLIC_KEY)
            keyArchive.loadKeys()
            return archive(keyArchive)
        } catch (e: Exception) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.SecureKeyArchiveException(
                "Failed to export keys",
                e,
            )
        }
    }

    override fun removeAllKeys() {
        try {
            keyManager.removeAllKeys()
        } catch (e: Exception) {
            logger.error("error $e")
            throw DeviceKeyManager.DeviceKeyManagerException.UnknownException(
                "Failed to remove all keys",
                e,
            )
        }
    }
}
