/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.keys

import androidx.test.core.app.ApplicationProvider
import com.sudoplatform.sudokeymanager.AndroidSQLiteStore
import com.sudoplatform.sudokeymanager.KeyManager
import com.sudoplatform.sudokeymanager.KeyManagerInterface
import com.sudoplatform.sudotelephony.BaseTests
import io.kotlintest.shouldBe
import io.kotlintest.shouldThrow
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.spongycastle.util.encoders.Base64
import java.util.UUID
import java.util.zip.GZIPInputStream

/**
 * Test the key archives [DefaultDeviceKeyManager] writes and reads, using a real key manager
 * over an SQLite key store so the archive bytes are the ones a host app would store.
 */
@RunWith(RobolectricTestRunner::class)
class DefaultDeviceKeyManagerTest : BaseTests() {
    private val password = "correct horse battery staple"

    private val keyManager by before {
        KeyManager(AndroidSQLiteStore(ApplicationProvider.getApplicationContext(), "tels-archive-${UUID.randomUUID()}"))
    }

    private val instanceUnderTest by before { DefaultDeviceKeyManager(keyManager, mockLogger) }

    @After
    fun fini() {
        runCatching { keyManager.removeAllKeys() }
    }

    /** Generates a key pair and returns its identifier and private key bytes. */
    private fun generateKeyPair(keyManager: KeyManagerInterface = this.keyManager): Pair<String, ByteArray> {
        val keyId = UUID.randomUUID().toString()
        keyManager.generateKeyPair(keyId, true)
        return keyId to keyManager.getPrivateKeyData(keyId)!!
    }

    /** The archive as stored, plus its decompressed form when it is gzip'd. */
    private fun readableForms(archive: ByteArray): List<String> =
        listOfNotNull(
            String(archive, Charsets.ISO_8859_1),
            runCatching { String(GZIPInputStream(archive.inputStream()).use { it.readBytes() }, Charsets.ISO_8859_1) }.getOrNull(),
        )

    /**
     * Whether [privateKey] appears in [archive]: in its bytes, or in any base64 value inside it.
     *
     * The archive writes a key as PKCS#8, which wraps the PKCS#1 bytes the key store returns, so
     * the key is looked for in the decoded bytes rather than by comparing base64 text.
     */
    private fun containsPrivateKey(
        archive: ByteArray,
        privateKey: ByteArray,
    ): Boolean {
        val key = String(privateKey, Charsets.ISO_8859_1)
        return readableForms(archive).any { form ->
            form.contains(key) ||
                BASE64_VALUE.findAll(form).any { match ->
                    runCatching { String(Base64.decode(match.value), Charsets.ISO_8859_1) }
                        .getOrNull()
                        ?.contains(key) == true
                }
        }
    }

    private companion object {
        /** A base64 value long enough to hold key material. */
        val BASE64_VALUE = Regex("[A-Za-z0-9+/]{64,}={0,2}")
    }

    @Test
    fun `exportKeys() should write the private keys in the clear`() {
        // Shows that containsPrivateKey detects the keys, so the password test below is meaningful.
        val (_, privateKey) = generateKeyPair()

        containsPrivateKey(instanceUnderTest.exportKeys(), privateKey) shouldBe true
    }

    @Test
    fun `exportKeys(password) should not contain any private key bytes`() {
        val (_, first) = generateKeyPair()
        val (_, second) = generateKeyPair()

        val archive = instanceUnderTest.exportKeys(password)

        containsPrivateKey(archive, first) shouldBe false
        containsPrivateKey(archive, second) shouldBe false
    }

    @Test
    fun `importKeys(password) should restore the keys exported with the password`() {
        val (keyId, privateKey) = generateKeyPair()
        val archive = instanceUnderTest.exportKeys(password)
        keyManager.removeAllKeys()

        instanceUnderTest.importKeys(archive, password)

        keyManager.getPrivateKeyData(keyId) shouldBe privateKey
    }

    @Test
    fun `importKeys(password) with the wrong password should throw and leave the keys in place`() {
        val (exportedKeyId, _) = generateKeyPair()
        val archive = instanceUnderTest.exportKeys(password)
        keyManager.removeAllKeys()
        val (ownKeyId, ownPrivateKey) = generateKeyPair()

        shouldThrow<DeviceKeyManager.DeviceKeyManagerException.InvalidPasswordException> {
            instanceUnderTest.importKeys(archive, "wrong password")
        }

        keyManager.getPrivateKeyData(ownKeyId) shouldBe ownPrivateKey
        keyManager.getPrivateKeyData(exportedKeyId) shouldBe null
    }

    @Test
    fun `importKeys(password) of an archive without a password should throw and leave the keys in place`() {
        generateKeyPair()
        val archive = instanceUnderTest.exportKeys()
        keyManager.removeAllKeys()
        val (ownKeyId, ownPrivateKey) = generateKeyPair()

        shouldThrow<DeviceKeyManager.DeviceKeyManagerException.SecureKeyArchiveException> {
            instanceUnderTest.importKeys(archive, password)
        }

        keyManager.getPrivateKeyData(ownKeyId) shouldBe ownPrivateKey
    }
}
