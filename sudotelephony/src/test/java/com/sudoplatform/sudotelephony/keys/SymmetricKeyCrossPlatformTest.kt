/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.keys

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.amazonaws.util.Base64
import com.sudoplatform.sudokeymanager.AndroidSQLiteStore
import com.sudoplatform.sudokeymanager.KeyManager
import com.sudoplatform.sudotelephony.BaseTests
import com.sudoplatform.sudotelephony.SudoTelephonyClient
import com.sudoplatform.sudotelephony.internal.data.blockedPhoneNumber.DefaultBlockedPhoneNumberSealer
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.BlockedPhoneNumberEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.blockedPhoneNumber.SealedBlockedPhoneNumberEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.SealedAttributeEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.common.SymmetricSealingAlgorithmEntity
import com.sudoplatform.sudotelephony.internal.domain.entities.phoneNumber.OwnerEntity
import io.kotlintest.shouldBe
import io.kotlintest.shouldNotBe
import org.json.JSONObject
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Date
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Test that values sealed with the user's symmetric key are interchangeable with the other
 * platforms' SDKs, using a real key store rather than a mock.
 *
 * The fixtures were produced by the Sudo Telephony JS SDK 4.0.0:
 * `DefaultDeviceKeyWorker.sealStringWithSymmetricKeyId` sealed [FIXTURE_PLAIN_TEXT] with the
 * 32-byte key `00 01 02 … 1f`, added to a `WebSudoCryptoProvider` as
 * [FIXTURE_KEY_ID], once with each algorithm. Each is `Base64(IV || ciphertext)` with a random
 * IV, so this proves Android reads the JS format byte for byte.
 *
 * The key archive fixture `keys/js-4.0.0-key-archive.json` was produced by the JS SDK 4.0.0
 * with `keys/generateJsKeyArchive.cjs` (in the test resources, which explains how to run it).
 * It holds a key archive the JS SDK exported after creating the user's symmetric key under the
 * default namespace, and a phone number its blocked phone number sealer sealed with that key.
 */
@RunWith(RobolectricTestRunner::class)
class SymmetricKeyCrossPlatformTest : BaseTests() {
    companion object {
        private const val FIXTURE_KEY_ID = "fixture-symmetric-key-id"
        private const val FIXTURE_PLAIN_TEXT = "+14155550123"
        private val FIXTURE_KEY = ByteArray(32) { it.toByte() }

        /** [FIXTURE_PLAIN_TEXT] sealed by the JS SDK with `AES/GCM/NoPadding`. */
        private const val JS_SEALED_AES_GCM = "hn9n73xy1Uyw0JXpu+JQgprTexsIWnk4it+DOWCVZok/sY26G7qVpg=="

        /** [FIXTURE_PLAIN_TEXT] sealed by the JS SDK with `AES/CBC/PKCS7Padding`. */
        private const val JS_SEALED_AES_CBC = "Pq4eUAl0Ahg0Gr1q8mL6DHfYGTJhlvwQnNZ6T+D+jqw="
    }

    private val context by before { ApplicationProvider.getApplicationContext<Context>() }

    /** Shared by both key stores, as two devices of one app would. */
    private val namespace by before { "tels-${UUID.randomUUID()}" }

    private val keyManagerA by before {
        KeyManager(AndroidSQLiteStore(context, namespace, "keys-a-${UUID.randomUUID()}"))
    }

    private val keyManagerB by before {
        KeyManager(AndroidSQLiteStore(context, namespace, "keys-b-${UUID.randomUUID()}"))
    }

    private val serviceKeyManagerA by before { serviceKeyManager(keyManagerA) }

    private val serviceKeyManagerB by before { serviceKeyManager(keyManagerB) }

    /** A key store under the default namespace, which the JS SDK exports its keys under. */
    private val defaultNamespaceKeyManager by before {
        KeyManager(
            AndroidSQLiteStore(
                context,
                SudoTelephonyClient.DEFAULT_KEY_NAMESPACE,
                "keys-default-${UUID.randomUUID()}",
            ),
        )
    }

    private fun serviceKeyManager(keyManager: KeyManager) =
        DefaultServiceKeyManager(
            keyRingServiceName = "sudo-telephony",
            userClient = mockUserClient,
            keyManager = keyManager,
            logger = mockLogger,
        )

    @After
    fun fini() {
        keyManagerA.removeAllKeys()
        keyManagerB.removeAllKeys()
        defaultNamespaceKeyManager.removeAllKeys()
    }

    @Test
    fun `unsealStringWithSymmetricKeyId() should unseal a value the JS SDK sealed with AES-GCM`() {
        keyManagerA.addSymmetricKey(FIXTURE_KEY, FIXTURE_KEY_ID)

        serviceKeyManagerA.unsealStringWithSymmetricKeyId(
            FIXTURE_KEY_ID,
            JS_SEALED_AES_GCM,
            SymmetricSealingAlgorithmEntity.AES_GCM_NO_PADDING,
        ) shouldBe FIXTURE_PLAIN_TEXT
    }

    @Test
    fun `unsealStringWithSymmetricKeyId() should unseal a value the JS SDK sealed with AES-CBC`() {
        keyManagerA.addSymmetricKey(FIXTURE_KEY, FIXTURE_KEY_ID)

        serviceKeyManagerA.unsealStringWithSymmetricKeyId(
            FIXTURE_KEY_ID,
            JS_SEALED_AES_CBC,
            SymmetricSealingAlgorithmEntity.AES_CBC_PKCS7_PADDING,
        ) shouldBe FIXTURE_PLAIN_TEXT
    }

    @Test
    fun `sealStringWithSymmetricKeyId() should seal in the JS format with AES-GCM`() {
        keyManagerA.addSymmetricKey(FIXTURE_KEY, FIXTURE_KEY_ID)

        val sealed = sealFixture(SymmetricSealingAlgorithmEntity.AES_GCM_NO_PADDING)
        val bytes = Base64.decode(sealed)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(FIXTURE_KEY, "AES"),
            GCMParameterSpec(128, bytes.copyOfRange(0, 12)),
        )
        String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8) shouldBe FIXTURE_PLAIN_TEXT
        sealFixture(SymmetricSealingAlgorithmEntity.AES_GCM_NO_PADDING) shouldNotBe sealed
    }

    @Test
    fun `sealStringWithSymmetricKeyId() should seal in the JS format with AES-CBC`() {
        keyManagerA.addSymmetricKey(FIXTURE_KEY, FIXTURE_KEY_ID)

        val sealed = sealFixture(SymmetricSealingAlgorithmEntity.AES_CBC_PKCS7_PADDING)
        val bytes = Base64.decode(sealed)

        // PKCS#5 padding is the JCE's name for PKCS#7 padding on 16-byte AES blocks.
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(FIXTURE_KEY, "AES"),
            IvParameterSpec(bytes.copyOfRange(0, 16)),
        )
        String(cipher.doFinal(bytes.copyOfRange(16, bytes.size)), Charsets.UTF_8) shouldBe FIXTURE_PLAIN_TEXT
        sealFixture(SymmetricSealingAlgorithmEntity.AES_CBC_PKCS7_PADDING) shouldNotBe sealed
    }

    @Test
    fun `exportKeys() and importKeys() should carry the symmetric key and its recorded identifier`() {
        val keyId = serviceKeyManagerA.getOrCreateSymmetricKey().keyId
        val sealed =
            serviceKeyManagerA.sealStringWithSymmetricKeyId(
                keyId,
                FIXTURE_PLAIN_TEXT,
                SymmetricSealingAlgorithmEntity.AES_GCM_NO_PADDING,
            )

        serviceKeyManagerB.importKeys(serviceKeyManagerA.exportKeys())

        serviceKeyManagerB.getCurrentSymmetricKeyId() shouldBe keyId
        serviceKeyManagerB.getOrCreateSymmetricKey() shouldBe SymmetricKeyResult(keyId = keyId, created = false)
        serviceKeyManagerB.unsealStringWithSymmetricKeyId(
            keyId,
            sealed,
            SymmetricSealingAlgorithmEntity.AES_GCM_NO_PADDING,
        ) shouldBe FIXTURE_PLAIN_TEXT
    }

    @Test
    fun `importKeys() should import a JS key archive and unseal a blocked number the JS SDK sealed`() {
        val fixture =
            JSONObject(
                javaClass.classLoader!!
                    .getResource("keys/js-4.0.0-key-archive.json")
                    .readText(),
            )
        val keyId = fixture.getString("keyId")
        val serviceKeyManager = serviceKeyManager(defaultNamespaceKeyManager)
        fixture.getString("namespace") shouldBe SudoTelephonyClient.DEFAULT_KEY_NAMESPACE

        serviceKeyManager.importKeys(Base64.decode(fixture.getString("archive")))

        serviceKeyManager.getCurrentSymmetricKeyId() shouldBe keyId
        serviceKeyManager.getOrCreateSymmetricKey() shouldBe SymmetricKeyResult(keyId = keyId, created = false)
        val blocked =
            SealedBlockedPhoneNumberEntity(
                id = "blockedPhoneNumberId",
                owner = "ownerId",
                owners = listOf(OwnerEntity(id = "sudoId", issuer = "sudoplatform.sudoservice")),
                sealedValue =
                    SealedAttributeEntity(
                        algorithm = fixture.getString("algorithm"),
                        keyId = keyId,
                        plainTextType = "string",
                        base64EncodedSealedData = fixture.getString("sealed"),
                    ),
                version = 1,
                createdAt = Date(1),
                updatedAt = Date(2),
            )
        val sealer =
            DefaultBlockedPhoneNumberSealer(
                serviceKeyManager = serviceKeyManager,
                sealingAlgorithm = SymmetricSealingAlgorithmEntity.AES_GCM_NO_PADDING,
                logger = mockLogger,
            )

        val result = sealer.unseal(listOf(blocked))

        result.failed shouldBe emptyList()
        result.unsealed shouldBe
            listOf(
                BlockedPhoneNumberEntity(
                    id = "blockedPhoneNumberId",
                    owner = "ownerId",
                    owners = listOf(OwnerEntity(id = "sudoId", issuer = "sudoplatform.sudoservice")),
                    phoneNumber = fixture.getString("plainText"),
                    version = 1,
                    createdAt = Date(1),
                    updatedAt = Date(2),
                ),
            )
        fixture.getString("plainText") shouldBe FIXTURE_PLAIN_TEXT
    }

    @Test
    fun `removeAllKeys() should clear the symmetric key and its recorded identifier`() {
        val keyId = serviceKeyManagerA.getOrCreateSymmetricKey().keyId

        serviceKeyManagerA.removeAllKeys()

        serviceKeyManagerA.getCurrentSymmetricKeyId() shouldBe null
        serviceKeyManagerA.symmetricKeyExists(keyId) shouldBe false
        keyManagerA.getPassword(DefaultServiceKeyManager.SYMMETRIC_KEY_ID_NAME) shouldBe null
    }

    private fun sealFixture(algorithm: SymmetricSealingAlgorithmEntity) =
        serviceKeyManagerA.sealStringWithSymmetricKeyId(FIXTURE_KEY_ID, FIXTURE_PLAIN_TEXT, algorithm)
}
