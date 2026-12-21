/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.types

import io.kotlintest.matchers.string.shouldContain
import io.kotlintest.matchers.string.shouldNotContain
import io.kotlintest.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.lang.reflect.Modifier
import java.util.Date

/**
 * Test that the public types holding message content, the other party's number or blocked
 * numbers redact them in `toString`, so logging an object or an exception that describes it
 * doesn't leak them.
 */
@RunWith(RobolectricTestRunner::class)
class RedactedToStringTest {
    private val date = Date(0)
    private val owners = listOf(Owner(id = "mockSudoId", issuer = "sudoplatform.sudoservice"))
    private val remotePhoneNumber = "+14155559876"
    private val body = "Meet me at the usual place at 9"

    private val message =
        PhoneMessage(
            id = "mockMessageId",
            owner = "mockOwner",
            owners = owners,
            phoneNumberId = "mockPhoneNumberId",
            conversationId = "mockConversationId",
            type = PhoneMessageType.Sms,
            direction = PhoneMessageDirection.Inbound,
            localPhoneNumber = "+14155550123",
            remotePhoneNumber = remotePhoneNumber,
            body = body,
            segmentCount = 1,
            mediaOmitted = false,
            seen = false,
            receivedAt = date,
            version = 1,
            createdAt = date,
            updatedAt = date,
        )

    /** Asserts [value]'s `toString` names every property of its class, so none was left out. */
    private fun shouldNameEveryProperty(value: Any) {
        val description = value.toString()
        value.javaClass.declaredFields
            .filterNot { Modifier.isStatic(it.modifiers) }
            .forEach { description shouldContain "${it.name}=" }
    }

    @Test
    fun `PhoneMessage should redact the body and the other party's number`() {
        val description = message.toString()

        description shouldContain "body=<redacted>"
        description shouldContain "remotePhoneNumber=<redacted>"
        description shouldNotContain body
        description shouldNotContain remotePhoneNumber
        description shouldContain "id=mockMessageId"
        description shouldContain "localPhoneNumber=+14155550123"
        shouldNameEveryProperty(message)
    }

    @Test
    fun `PhoneMessage should show a withheld number as null`() {
        message.copy(remotePhoneNumber = null).toString() shouldContain "remotePhoneNumber=null"
    }

    @Test
    fun `PhoneMessage should keep equality and copy unchanged`() {
        message.copy() shouldBe message
        (message.copy(body = "other") == message) shouldBe false
    }

    @Test
    fun `PhoneMessageReceivedNotification should redact the body preview and the sender's number`() {
        val notification =
            PhoneMessageReceivedNotification(
                messageId = "mockMessageId",
                owner = "mockOwner",
                sudoId = "mockSudoId",
                phoneNumberId = "mockPhoneNumberId",
                conversationId = "mockConversationId",
                remotePhoneNumber = remotePhoneNumber,
                bodyPreview = body,
                bodyTruncated = false,
                mediaOmitted = false,
                receivedAt = date,
            )

        val description = notification.toString()

        description shouldContain "bodyPreview=<redacted>"
        description shouldContain "remotePhoneNumber=<redacted>"
        description shouldNotContain body
        description shouldNotContain remotePhoneNumber
        description shouldContain "messageId=mockMessageId"
        shouldNameEveryProperty(notification)
    }

    @Test
    fun `BlockedPhoneNumber should redact the blocked number`() {
        val blocked =
            BlockedPhoneNumber(
                id = "mockBlockId",
                owner = "mockOwner",
                owners = owners,
                phoneNumberId = "mockPhoneNumberId",
                phoneNumber = remotePhoneNumber,
                version = 1,
                createdAt = date,
                updatedAt = date,
            )

        val description = blocked.toString()

        description shouldContain "phoneNumber=<redacted>"
        description shouldNotContain remotePhoneNumber
        description shouldContain "id=mockBlockId"
        shouldNameEveryProperty(blocked)
    }
}
