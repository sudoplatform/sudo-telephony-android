/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.samples

import android.content.Context
import com.google.firebase.messaging.RemoteMessage
import com.sudoplatform.sudonotification.NotificationDeviceInputProvider
import com.sudoplatform.sudonotification.SudoNotificationClient
import com.sudoplatform.sudonotification.types.NotificationSettingsInput
import com.sudoplatform.sudotelephony.BaseTests
import com.sudoplatform.sudotelephony.SudoTelephonyClient
import com.sudoplatform.sudotelephony.SudoTelephonyNotifiableClient
import com.sudoplatform.sudotelephony.SudoTelephonyNotificationHandler
import com.sudoplatform.sudotelephony.initTelephonyNotifications
import com.sudoplatform.sudotelephony.setTelephonyNotificationsForConversationId
import com.sudoplatform.sudotelephony.subscription.PhoneMessageSubscriber
import com.sudoplatform.sudotelephony.subscription.PhoneNumberSubscriber
import com.sudoplatform.sudotelephony.subscription.Subscriber
import com.sudoplatform.sudotelephony.types.ListAPIResult
import com.sudoplatform.sudotelephony.types.PhoneMessageEvent
import com.sudoplatform.sudotelephony.types.PhoneMessageReceivedNotification
import com.sudoplatform.sudotelephony.types.PhoneNumber
import com.sudoplatform.sudotelephony.types.inputs.BlockPhoneNumbersInput
import com.sudoplatform.sudotelephony.types.inputs.DeletePhoneMessagesInput
import com.sudoplatform.sudotelephony.types.inputs.ListBlockedPhoneNumbersInput
import com.sudoplatform.sudotelephony.types.inputs.ListPhoneMessagesForConversationIdInput
import com.sudoplatform.sudotelephony.types.inputs.ListPhoneMessagesForPhoneNumberIdInput
import com.sudoplatform.sudotelephony.types.inputs.ListPhoneNumbersForSudoIdInput
import com.sudoplatform.sudotelephony.types.inputs.ListPhoneNumbersInput
import com.sudoplatform.sudotelephony.types.inputs.ProvisionPhoneNumberInput
import com.sudoplatform.sudotelephony.types.inputs.SearchAvailablePhoneNumbersInput
import com.sudoplatform.sudotelephony.types.inputs.UnblockPhoneNumbersInput
import com.sudoplatform.sudotelephony.types.inputs.UpdatePhoneMessagesInput
import com.sudoplatform.sudouser.SudoPlatformSignInCallback
import com.sudoplatform.sudouser.SudoUserClient
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner

/**
 * These are sample snippets of code that are included in the generated documentation. They
 * are placed here in the test code so that at least we know they will compile.
 */
@RunWith(RobolectricTestRunner::class)
@Suppress("UNUSED_VARIABLE")
class Samples : BaseTests() {
    private val context by before { mock<Context>() }

    @Test
    fun mockTest() {
        // Just to keep junit happy
    }

    fun sudoTelephonyClient(sudoUserClient: SudoUserClient) {
        val telephonyClient =
            SudoTelephonyClient
                .builder()
                .setContext(context)
                .setSudoUserClient(sudoUserClient)
                .build()
    }

    // The client holds the callback weakly, so keep it in a field that outlives the client.
    private lateinit var signInCallback: SudoPlatformSignInCallback

    fun setSignInCallback(
        telephonyClient: SudoTelephonyClient,
        sudoUserClient: SudoUserClient,
    ) {
        signInCallback =
            object : SudoPlatformSignInCallback {
                override suspend fun signIn() {
                    // Throwing here stops the operation that needed the sign in.
                    sudoUserClient.signInWithKey()
                }
            }
        telephonyClient.setSignInCallback(signInCallback)
    }

    suspend fun getSupportedCountries(telephonyClient: SudoTelephonyClient) {
        val supportedCountries = telephonyClient.getSupportedCountries()
        // "US", "CA", ... Pass one of these as the country code of a phone number search.
    }

    suspend fun getConfigurationData(telephonyClient: SudoTelephonyClient) {
        val config = telephonyClient.getConfigurationData()
        if (config.sudoOwnershipProofRequired) {
            // Provisioning must pass a Sudo ownership proof, so every number belongs to a Sudo.
        }
        val pageSize = config.listMaxLimit
    }

    suspend fun searchAvailablePhoneNumbers(telephonyClient: SudoTelephonyClient) {
        val search =
            telephonyClient.searchAvailablePhoneNumbers(
                SearchAvailablePhoneNumbersInput(
                    countryCode = "US",
                    areaCode = "415",
                    limit = 5,
                ),
            )
        // Pass search.id as the search id when provisioning one of search.results.
        val firstAvailable = search.results.firstOrNull()?.phoneNumber
    }

    suspend fun provisionPhoneNumber(
        telephonyClient: SudoTelephonyClient,
        getOwnershipProof: suspend (audience: String) -> String,
    ) {
        val search =
            telephonyClient.searchAvailablePhoneNumbers(
                SearchAvailablePhoneNumbersInput(countryCode = "US", areaCode = "415"),
            )
        val available = search.results.first()

        // A proof makes the number belong to a Sudo. Request it for the telephony audience,
        // for example with sudoProfilesClient.getOwnershipProof(sudo, audience).
        val ownershipProof = getOwnershipProof(SudoTelephonyClient.OWNERSHIP_PROOF_AUDIENCE)

        // The SDK generates the key pair that seals the number's messages and keeps the
        // private key in the device key store.
        val phoneNumber =
            telephonyClient.provisionPhoneNumber(
                ProvisionPhoneNumberInput(
                    searchId = search.id,
                    phoneNumber = available.phoneNumber,
                    ownershipProofToken = ownershipProof,
                ),
            )
        // phoneNumber.sudoId is the Sudo the proof was issued for.
        // phoneNumber.state is PROVISIONING until the order completes with the provider.
    }

    suspend fun deprovisionPhoneNumber(
        telephonyClient: SudoTelephonyClient,
        phoneNumberId: String,
    ) {
        // Only an ACTIVE or SUSPENDED number can be released; the allowance comes back at
        // once and the number returns to the carrier in the background.
        val released = telephonyClient.deprovisionPhoneNumber(phoneNumberId)
        // released.state is RELEASED.
    }

    suspend fun getPhoneNumber(
        telephonyClient: SudoTelephonyClient,
        phoneNumberId: String,
    ) {
        // Null when the number does not belong to the caller. Poll this to follow a number
        // out of PROVISIONING.
        val phoneNumber = telephonyClient.getPhoneNumber(phoneNumberId)
        val state = phoneNumber?.state
    }

    suspend fun listPhoneNumbers(telephonyClient: SudoTelephonyClient) {
        var nextToken: String? = null
        val allNumbers = mutableListOf<com.sudoplatform.sudotelephony.types.PhoneNumber>()
        do {
            val page = telephonyClient.listPhoneNumbers(ListPhoneNumbersInput(nextToken = nextToken))
            allNumbers.addAll(page.items)
            nextToken = page.nextToken
        } while (nextToken != null)
    }

    suspend fun listPhoneNumbersForSudoId(
        telephonyClient: SudoTelephonyClient,
        sudoId: String,
    ) {
        var nextToken: String? = null
        val sudoNumbers = mutableListOf<PhoneNumber>()
        do {
            val page =
                telephonyClient.listPhoneNumbersForSudoId(
                    ListPhoneNumbersForSudoIdInput(sudoId = sudoId, nextToken = nextToken),
                )
            sudoNumbers.addAll(page.items)
            nextToken = page.nextToken
        } while (nextToken != null)
    }

    suspend fun getPhoneMessage(
        telephonyClient: SudoTelephonyClient,
        messageId: String,
    ) {
        // The other party's number and the text are unsealed with the private key held on
        // this device, so body and remotePhoneNumber are readable here.
        val message = telephonyClient.getPhoneMessage(messageId)
        val body = message?.body
    }

    suspend fun listPhoneMessagesForPhoneNumberId(
        telephonyClient: SudoTelephonyClient,
        phoneNumberId: String,
    ) {
        // Newest first across every conversation of the number.
        when (
            val result =
                telephonyClient.listPhoneMessagesForPhoneNumberId(
                    ListPhoneMessagesForPhoneNumberIdInput(phoneNumberId = phoneNumberId),
                )
        ) {
            is ListAPIResult.Success ->
                result.result.items.forEach { message ->
                    println("${message.remotePhoneNumber}: ${message.body}")
                }
            is ListAPIResult.Partial -> {
                result.result.items.forEach { message ->
                    println("${message.remotePhoneNumber}: ${message.body}")
                }
                // These could not be unsealed, so they have no text or remote number.
                result.result.failed.forEach { failed ->
                    println("${failed.partial.id} unreadable: ${failed.cause.message}")
                }
            }
        }
    }

    suspend fun listPhoneMessagesForConversationId(
        telephonyClient: SudoTelephonyClient,
        conversationId: String,
    ) {
        // One conversation, newest first. Messages carry their conversationId.
        when (
            val result =
                telephonyClient.listPhoneMessagesForConversationId(
                    ListPhoneMessagesForConversationIdInput(conversationId = conversationId),
                )
        ) {
            is ListAPIResult.Success ->
                result.result.items.forEach { message ->
                    println("${message.remotePhoneNumber}: ${message.body}")
                }
            is ListAPIResult.Partial -> {
                result.result.items.forEach { message ->
                    println("${message.remotePhoneNumber}: ${message.body}")
                }
                result.result.failed.forEach { failed ->
                    println("${failed.partial.id} unreadable: ${failed.cause.message}")
                }
            }
        }
    }

    suspend fun deletePhoneMessages(
        telephonyClient: SudoTelephonyClient,
        messageIds: List<String>,
    ) {
        val result = telephonyClient.deletePhoneMessages(DeletePhoneMessagesInput(ids = messageIds))
        // The batch can partially succeed, so check both lists.
        val notDeleted = result.failedIds
    }

    suspend fun updatePhoneMessages(
        telephonyClient: SudoTelephonyClient,
        messageIds: List<String>,
    ) {
        // Mark a conversation as read.
        val result =
            telephonyClient.updatePhoneMessages(
                UpdatePhoneMessagesInput(ids = messageIds, seen = true),
            )
        val notUpdated = result.failedIds
    }

    suspend fun blockPhoneNumbers(
        telephonyClient: SudoTelephonyClient,
        phoneNumberId: String,
    ) {
        // Block for every phone number of the user, including numbers provisioned later.
        val result =
            telephonyClient.blockPhoneNumbers(
                BlockPhoneNumbersInput(phoneNumbers = listOf("+14155559876")),
            )
        // Or block only for one phone number.
        telephonyClient.blockPhoneNumbers(
            BlockPhoneNumbersInput(phoneNumbers = listOf("+14155559877"), phoneNumberId = phoneNumberId),
        )
        // The first block on a device creates the user's symmetric key, so back the keys up
        // again.
        val keyArchive = telephonyClient.exportKeys()
    }

    suspend fun unblockPhoneNumbers(
        telephonyClient: SudoTelephonyClient,
        blockIds: List<String>,
    ) {
        // Unblock by the IDs listBlockedPhoneNumbers returns. Repeating it still succeeds.
        val result = telephonyClient.unblockPhoneNumbers(UnblockPhoneNumbersInput(ids = blockIds))
        val notUnblocked = result.failedIds
    }

    suspend fun listBlockedPhoneNumbers(telephonyClient: SudoTelephonyClient) {
        // Every block of the user, oldest first, a page at a time.
        var nextToken: String? = null
        do {
            when (
                val result =
                    telephonyClient.listBlockedPhoneNumbers(
                        ListBlockedPhoneNumbersInput(nextToken = nextToken),
                    )
            ) {
                is ListAPIResult.Success -> {
                    result.result.items.forEach { blocked -> println("${blocked.id}: ${blocked.phoneNumber}") }
                    nextToken = result.result.nextToken
                }
                is ListAPIResult.Partial -> {
                    result.result.items.forEach { blocked -> println("${blocked.id}: ${blocked.phoneNumber}") }
                    // These could not be unsealed on this device, for example after reset(),
                    // so they have no number. They can still be unblocked by ID.
                    result.result.failed.forEach { failed ->
                        println("${failed.partial.id} unreadable: ${failed.cause.message}")
                    }
                    nextToken = result.result.nextToken
                }
            }
        } while (nextToken != null)
    }

    suspend fun subscribeToPhoneNumbers(telephonyClient: SudoTelephonyClient) {
        telephonyClient.subscribeToPhoneNumbers(
            subscriptionId = "my-subscription",
            subscriber =
                object : PhoneNumberSubscriber {
                    override fun phoneNumberUpdated(phoneNumber: PhoneNumber) {
                        // Reports a provisioning number becoming ACTIVE or FAILED.
                        println("${phoneNumber.phoneNumber} is now ${phoneNumber.state}")
                    }

                    override fun connectionStatusChanged(state: Subscriber.ConnectionState) {
                        // On Disconnected every subscriber is dropped, so subscribe again.
                        if (state is Subscriber.ConnectionState.Disconnected) {
                            println("phone number subscription ended: ${state.cause}")
                        }
                    }
                },
        )
    }

    suspend fun subscribeToPhoneMessages(telephonyClient: SudoTelephonyClient) {
        telephonyClient.subscribeToPhoneMessages(
            subscriptionId = "my-subscription",
            subscriber =
                object : PhoneMessageSubscriber {
                    override fun phoneMessageEvent(event: PhoneMessageEvent) {
                        // The event carries no text; fetch the message to read it.
                        println("message ${event.id} of Sudo ${event.sudoId} was ${event.changeType}")
                    }

                    override fun connectionStatusChanged(state: Subscriber.ConnectionState) {
                        println("phone message subscription $state")
                    }
                },
        )
    }

    @Suppress("DEPRECATION")
    suspend fun exportKeys(telephonyClient: SudoTelephonyClient) {
        // The archive holds the private keys that unseal message content, so treat it as a
        // secret: store it encrypted and transfer it over a channel you trust.
        val archive: ByteArray = telephonyClient.exportKeys()
    }

    @Suppress("DEPRECATION")
    suspend fun importKeys(
        telephonyClient: SudoTelephonyClient,
        archive: ByteArray,
    ) {
        // Replaces every key on this device, making the numbers' messages readable here.
        telephonyClient.importKeys(archive)
    }

    suspend fun exportKeysWithPassword(
        telephonyClient: SudoTelephonyClient,
        password: String,
    ) {
        // The archive is encrypted with a key derived from the password. Ask the user for a
        // strong password, and don't store it alongside the archive.
        val archive: ByteArray = telephonyClient.exportKeys(password)
    }

    suspend fun importKeysWithPassword(
        telephonyClient: SudoTelephonyClient,
        archive: ByteArray,
        password: String,
    ) {
        try {
            // Replaces every key on this device, making the numbers' messages readable here.
            telephonyClient.importKeys(archive, password)
        } catch (e: SudoTelephonyClient.CryptographicKeysException.InvalidPasswordException) {
            // The password is wrong. The keys already on this device are kept, so ask again.
        }
    }

    suspend fun createSingletonKeysIfAbsent(telephonyClient: SudoTelephonyClient) {
        // The client must be built with setEnforceSingletonKeyPair(true). Call this after
        // signing in, and again after importing keys, before provisioning a number.
        val result = telephonyClient.createSingletonKeysIfAbsent()
        if (result.keyPair.created) {
            // The device's key material changed: back the keys up again with exportKeys().
        }
    }

    fun sudoTelephonyNotificationHandler() {
        val handler =
            object : SudoTelephonyNotificationHandler {
                override fun onPhoneMessageReceived(notification: PhoneMessageReceivedNotification) {
                    // Pushes are data-only, so post a notification for the user here. Fetch the
                    // full message with getPhoneMessage(notification.id) if the preview isn't
                    // enough.
                }
            }
    }

    fun sudoTelephonyNotifiableClient(
        sudoUserClient: SudoUserClient,
        handler: SudoTelephonyNotificationHandler,
    ) {
        // Use the same key manager settings as the SudoTelephonyClient, so the phone number
        // keys are found.
        val telephonyNotifiableClient =
            SudoTelephonyNotifiableClient
                .builder()
                .setContext(context)
                .setNotificationHandler(handler)
                .build()

        val notificationClient =
            SudoNotificationClient
                .builder()
                .setContext(context)
                .setSudoUserClient(sudoUserClient)
                .setNotifiableClients(listOf(telephonyNotifiableClient))
                .build()
    }

    suspend fun enableTelephonyNotifications(
        notificationClient: SudoNotificationClient,
        telephonyNotifiableClient: SudoTelephonyNotifiableClient,
        device: NotificationDeviceInputProvider,
    ) {
        notificationClient.registerNotification(device)

        // Without the default rules from initTelephonyNotifications(), no telephony pushes
        // are sent. The schema must be included for the service to accept the rules.
        val config =
            notificationClient
                .getNotificationConfiguration(device)
                .initTelephonyNotifications()
                .setTelephonyNotificationsForConversationId("mutedConversationId", enabled = false)
        notificationClient.setNotificationConfiguration(
            NotificationSettingsInput(
                bundleId = device.bundleIdentifier,
                deviceId = device.deviceIdentifier,
                filter = config.configs,
                services = listOf(telephonyNotifiableClient.getSchema()),
            ),
        )
    }

    fun processNotification(
        notificationClient: SudoNotificationClient,
        message: RemoteMessage,
    ) {
        // Call from FirebaseMessagingService.onMessageReceived. The notification client throws
        // for a message that isn't from the Sudo Platform, so guard the call.
        try {
            notificationClient.process(message)
        } catch (e: Exception) {
            // Not a Sudo Platform push.
        }
    }
}
