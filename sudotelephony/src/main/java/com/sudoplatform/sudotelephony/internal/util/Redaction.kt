/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.sudoplatform.sudotelephony.internal.util

import java.lang.reflect.Field
import java.lang.reflect.Modifier

/** Printed in place of a value that must not reach logs or crash reports. */
internal const val REDACTED = "<redacted>"

/**
 * [REDACTED] for a value that is present.
 *
 * @param value The value to hide.
 * @return [REDACTED], or `null` when there is no value, since its absence reveals nothing.
 */
internal fun redact(value: Any?): String = if (value == null) "null" else REDACTED

/**
 * Describes this object in the format of a data class's generated `toString`, with the
 * properties named in [redacted] replaced by [REDACTED]. Every property backed by a field
 * is listed, so a property added later is printed without changing the caller.
 *
 * @param redacted The names of the properties to redact.
 * @return For example `PhoneMessage(id=mockId, body=<redacted>, ...)`.
 */
internal fun Any.toRedactedString(vararg redacted: String): String {
    val fields = javaClass.declaredFields.filterNot { Modifier.isStatic(it.modifiers) || it.isSynthetic }
    val names = fields.map(Field::getName).toSet()
    val redactAll = redacted.any { it !in names }
    return fields.joinToString(prefix = "${javaClass.simpleName}(", postfix = ")") { field ->
        field.isAccessible = true
        val value = field.get(this)
        "${field.name}=${if (redactAll || field.name in redacted) redact(value) else value}"
    }
}
