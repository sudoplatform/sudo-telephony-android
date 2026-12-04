/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.client

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sudoplatform.sudokeymanager.AndroidSQLiteStore
import com.sudoplatform.sudokeymanager.KeyManager
import com.sudoplatform.sudotelephony.BaseIntegrationTest
import com.sudoplatform.sudotelephony.SudoTelephonyClient
import com.sudoplatform.sudotelephony.SudoTelephonyClient.BlockedPhoneNumberException
import com.sudoplatform.sudotelephony.types.BlockedPhoneNumber
import com.sudoplatform.sudotelephony.types.BlockedPhoneNumberBatchResult
import com.sudoplatform.sudotelephony.types.ListAPIResult
import com.sudoplatform.sudotelephony.types.PartialBlockedPhoneNumber
import com.sudoplatform.sudotelephony.types.inputs.BlockPhoneNumbersInput
import com.sudoplatform.sudotelephony.types.inputs.ListBlockedPhoneNumbersInput
import com.sudoplatform.sudotelephony.types.inputs.UnblockPhoneNumbersInput
import io.kotlintest.matchers.types.shouldBeInstanceOf
import io.kotlintest.shouldBe
import io.kotlintest.shouldNotBe
import io.kotlintest.shouldThrow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import kotlin.random.Random

/**
 * Test the operation of [SudoTelephonyClient.blockPhoneNumbers],
 * [SudoTelephonyClient.unblockPhoneNumbers] and [SudoTelephonyClient.listBlockedPhoneNumbers]
 * against a deployed telephony service.
 *
 * The numbers blocked are random numbers in the 555 range. Every block a test creates is
 * removed after it.
 */
@RunWith(AndroidJUnit4::class)
class BlockedPhoneNumberIntegrationTest : BaseIntegrationTest() {
    /** IDs of the blocks the running test created, removed by [unblockCreatedBlocks]. */
    private val blockedIds = mutableSetOf<String>()

    /** Numbers this run has used, so a test never reuses one. */
    private val usedNumbers = mutableSetOf<String>()

    /** Clients standing in for a second device, closed by [unblockCreatedBlocks]. */
    private val devices = mutableListOf<SudoTelephonyClient>()

    /** Every block of a list, read page by page. */
    private data class AllBlocks(
        val items: List<BlockedPhoneNumber>,
        val failed: List<PartialBlockedPhoneNumber>,
        val failedCauses: List<Exception>,
    )

    @After
    fun unblockCreatedBlocks() =
        runBlocking {
            if (blockedIds.isNotEmpty()) {
                runCatching { telephonyClient.unblockPhoneNumbers(UnblockPhoneNumbersInput(ids = blockedIds.toList())) }
                    .onFailure { logger.error("failed to unblock: $it") }
            }
            blockedIds.clear()
            devices.forEach { device ->
                runCatching { device.reset() }
                    .onFailure { logger.error("failed to reset the second device: $it") }
            }
            devices.clear()
        }

    /** Numbers in the 555 range that this run has not used yet. */
    private fun testNumbers(count: Int): List<String> {
        val numbers = mutableListOf<String>()
        while (numbers.size < count) {
            val phoneNumber = "+1415555${Random.nextInt(10_000).toString().padStart(4, '0')}"
            if (usedNumbers.add(phoneNumber)) {
                numbers.add(phoneNumber)
            }
        }
        return numbers
    }

    /** A second client for the same user, with its own key store, as on another device. */
    private fun newDevice(): SudoTelephonyClient =
        SudoTelephonyClient
            .builder()
            .setContext(context)
            .setSudoUserClient(userClient)
            .setLogger(logger)
            .setKeyManager(
                // A key archive imports only into the namespace it was exported from, so this
                // shares the main client's namespace, with a database of its own. It is a plain
                // KeyManager, not an AndroidKeyManager: AndroidKeyManager.removeAllKeys replaces
                // the namespace's Android Keystore master key, which would leave the main
                // client's keys unreadable once reset() runs.
                KeyManager(
                    AndroidSQLiteStore(
                        context,
                        SudoTelephonyClient.DEFAULT_KEY_NAMESPACE,
                        "tels-block-${UUID.randomUUID()}",
                    ),
                ),
            ).build()
            .also { devices.add(it) }

    private suspend fun block(
        phoneNumbers: List<String>,
        phoneNumberId: String? = null,
    ): List<String> {
        val result =
            telephonyClient.blockPhoneNumbers(
                BlockPhoneNumbersInput(phoneNumbers = phoneNumbers, phoneNumberId = phoneNumberId),
            )
        blockedIds.addAll(result.succeededIds)
        result.failedIds shouldBe emptyList()
        return result.succeededIds
    }

    private suspend fun listAll(
        client: SudoTelephonyClient,
        input: ListBlockedPhoneNumbersInput = ListBlockedPhoneNumbersInput(),
    ): AllBlocks {
        val items = mutableListOf<BlockedPhoneNumber>()
        val failed = mutableListOf<PartialBlockedPhoneNumber>()
        val failedCauses = mutableListOf<Exception>()
        var nextToken: String? = null
        do {
            nextToken =
                when (val page = client.listBlockedPhoneNumbers(input.copy(nextToken = nextToken))) {
                    is ListAPIResult.Success -> {
                        items.addAll(page.result.items)
                        page.result.nextToken
                    }
                    is ListAPIResult.Partial -> {
                        items.addAll(page.result.items)
                        failed.addAll(page.result.failed.map { it.partial })
                        failedCauses.addAll(page.result.failed.map { it.cause })
                        page.result.nextToken
                    }
                }
        } while (nextToken != null)
        return AllBlocks(items, failed, failedCauses)
    }

    private fun ListAPIResult<BlockedPhoneNumber, PartialBlockedPhoneNumber>.pageItems(): List<BlockedPhoneNumber> =
        when (this) {
            is ListAPIResult.Success -> result.items
            is ListAPIResult.Partial -> result.items
        }

    private fun ListAPIResult<BlockedPhoneNumber, PartialBlockedPhoneNumber>.pageNextToken(): String? =
        when (this) {
            is ListAPIResult.Success -> result.nextToken
            is ListAPIResult.Partial -> result.nextToken
        }

    @Test
    fun blockPhoneNumbersShouldBlockForEveryPhoneNumberAndListThemUnsealed() =
        runBlocking {
            val phoneNumbers = testNumbers(2)
            val ids = block(phoneNumbers)
            ids.size shouldBe 2

            val (items, failed) = listAll(telephonyClient)
            failed shouldBe emptyList()
            items.map { it.id }.sorted() shouldBe ids.sorted()
            ids.forEachIndexed { index, id ->
                val item = items.single { it.id == id }
                item.phoneNumber shouldBe phoneNumbers[index]
                item.phoneNumberId shouldBe null
                item.sudoId shouldBe null
                item.owner shouldBe userClient.getSubject()
            }
        }

    @Test
    fun blockPhoneNumbersShouldReturnTheSameIdsWhenTheNumbersAreBlockedAgain() =
        runBlocking {
            val phoneNumbers = testNumbers(2)
            val ids = block(phoneNumbers)

            block(phoneNumbers) shouldBe ids
        }

    @Test
    fun unblockPhoneNumbersShouldSucceedAndRepeatingItShouldStillSucceed() =
        runBlocking {
            val ids = block(testNumbers(2))

            telephonyClient.unblockPhoneNumbers(UnblockPhoneNumbersInput(ids = ids)) shouldBe
                BlockedPhoneNumberBatchResult(succeededIds = ids, failedIds = emptyList())
            telephonyClient.unblockPhoneNumbers(UnblockPhoneNumbersInput(ids = ids)) shouldBe
                BlockedPhoneNumberBatchResult(succeededIds = ids, failedIds = emptyList())

            val (items) = listAll(telephonyClient)
            items.filter { it.id in ids } shouldBe emptyList()
        }

    @Test
    fun blockPhoneNumbersShouldSplitAListLongerThanTheBlockLimitIntoSeveralRequests() =
        runBlocking {
            val blockPhoneNumbersLimit = telephonyClient.getConfigurationData().blockPhoneNumbersLimit

            val ids = block(testNumbers(blockPhoneNumbersLimit + 5))

            ids.size shouldBe blockPhoneNumbersLimit + 5
            ids.toSet().size shouldBe blockPhoneNumbersLimit + 5
        }

    @Test
    fun listBlockedPhoneNumbersShouldPageThroughTheList() =
        runBlocking {
            val ids = block(testNumbers(2))

            val first = telephonyClient.listBlockedPhoneNumbers(ListBlockedPhoneNumbersInput(limit = 1))
            first.pageItems().size shouldBe 1
            first.pageNextToken() shouldNotBe null

            val second =
                telephonyClient.listBlockedPhoneNumbers(
                    ListBlockedPhoneNumbersInput(limit = 1, nextToken = first.pageNextToken()),
                )
            second.pageItems().size shouldBe 1
            (first.pageItems() + second.pageItems()).map { it.id }.sorted() shouldBe ids.sorted()
        }

    @Test
    fun blockPhoneNumbersShouldRejectAPhoneNumberThatDoesNotExist() =
        runBlocking {
            shouldThrow<BlockedPhoneNumberException.PhoneNumberNotFoundException> {
                telephonyClient.blockPhoneNumbers(
                    BlockPhoneNumbersInput(
                        phoneNumbers = testNumbers(1),
                        phoneNumberId = UUID.randomUUID().toString(),
                    ),
                )
            }
            Unit
        }

    @Test
    fun blockPhoneNumbersShouldBlockForOnePhoneNumberAndListItByThatPhoneNumber() =
        runBlocking {
            val number = provisionANumber().number
            val userWideId = block(testNumbers(1)).single()
            val phoneNumbers = testNumbers(1)

            val scopedId = block(phoneNumbers, number.id).single()
            scopedId shouldNotBe userWideId

            val (items, failed) = listAll(telephonyClient, ListBlockedPhoneNumbersInput(phoneNumberId = number.id))
            failed shouldBe emptyList()
            items.size shouldBe 1
            items.first().id shouldBe scopedId
            items.first().phoneNumber shouldBe phoneNumbers.first()
            items.first().phoneNumberId shouldBe number.id
        }

    @Test
    fun listBlockedPhoneNumbersShouldListTheNumbersUnsealedOnADeviceThatImportedTheKeys() =
        runBlocking {
            val phoneNumbers = testNumbers(2)
            val ids = block(phoneNumbers)
            val device = newDevice()

            device.importKeys(telephonyClient.exportKeys())

            val (items, failed) = listAll(device)
            failed shouldBe emptyList()
            ids.map { id -> items.find { it.id == id }?.phoneNumber } shouldBe phoneNumbers
        }

    @Test
    fun listBlockedPhoneNumbersShouldReturnBlocksAsFailedAfterAResetAndTheyCanStillBeUnblocked() =
        runBlocking {
            val ids = block(testNumbers(2))
            val device = newDevice()
            device.importKeys(telephonyClient.exportKeys())

            device.reset()

            device.listBlockedPhoneNumbers().shouldBeInstanceOf<ListAPIResult.Partial<*, *>>()
            val (items, failed, failedCauses) = listAll(device)
            items shouldBe emptyList()
            failed.map { it.id }.sorted() shouldBe ids.sorted()
            failedCauses.forEach { it.shouldBeInstanceOf<BlockedPhoneNumberException.UnsealingFailedException>() }

            val failedIds = failed.map { it.id }
            device.unblockPhoneNumbers(UnblockPhoneNumbersInput(ids = failedIds)) shouldBe
                BlockedPhoneNumberBatchResult(succeededIds = failedIds, failedIds = emptyList())
        }
}
