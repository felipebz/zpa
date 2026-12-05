//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.metadata

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.databind.ObjectMapper
import com.felipebz.zpa.utils.log.Loggers
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.*

/** What a host variable written `:qualifier.name` names in a form, as [FormsMetadata.hostVariable] looks it up. */
public sealed interface FormsHostVariable {
    /** `:global.name`: a global variable, which any code may create at run time. */
    public data object Global : FormsHostVariable

    /** `:system.name`: a system variable of Forms. */
    public class System(public val name: String) : FormsHostVariable

    /** `:parameter.name`: the parameters of that name; empty when the metadata lists none of that name. */
    public class Parameter(public val parameters: List<FormsParameter>) : FormsHostVariable

    /** `:block.item`: the blocks named by the qualifier, and the items of that name in them. */
    public class Item(public val blocks: List<Block>, public val items: List<FormsItem>) : FormsHostVariable
}

/**
 * An item of a block: its [name], and, when the metadata states them, the [dataType] Forms Builder writes for it
 * (`CHAR`, `NUMBER`, `DATE`, `DATETIME`, `LONG`, or a legacy one such as `ALPHA` or `INT`) and its [maxLength]. In the
 * JSON an item is its name alone (`"order_id"`) or an object (`{"name": "order_id", "dataType": "NUMBER"}`). A
 * missing or unrecognized [dataType] means the type is not known.
 */
public class FormsItem @JsonCreator(mode = JsonCreator.Mode.PROPERTIES) constructor(
    @JsonProperty("name") public val name: String,
    @JsonProperty("dataType") public val dataType: String? = null,
    @JsonProperty("maxLength") public val maxLength: Int? = null
) {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public constructor(name: String) : this(name, null, null)

    override fun toString(): String = name + (dataType?.let { " $it" } ?: "") + (maxLength?.let { "($it)" } ?: "")
}

/**
 * A parameter of the form (`:parameter.name`): its [name], and, when the metadata states them, its Forms [dataType]
 * and [maxLength], as for [FormsItem].
 */
public class FormsParameter @JsonCreator(mode = JsonCreator.Mode.PROPERTIES) constructor(
    @JsonProperty("name") public val name: String,
    @JsonProperty("dataType") public val dataType: String? = null,
    @JsonProperty("maxLength") public val maxLength: Int? = null
) {
    override fun toString(): String = name + (dataType?.let { " $it" } ?: "") + (maxLength?.let { "($it)" } ?: "")
}

/** A block of the form: its [name] and its items, in order. */
public class Block @JsonCreator(mode = JsonCreator.Mode.PROPERTIES) constructor(
    @JsonProperty("name") public val name: String,
    @JsonProperty("items") itemDefinitions: List<FormsItem>?
) {
    @JvmOverloads
    public constructor(name: String = "", items: Array<String> = emptyArray()) : this(name, items.map(::FormsItem))

    /** The items, with what the metadata states of each. */
    public val itemDefinitions: List<FormsItem> = itemDefinitions.orEmpty()

    /** The names of the items. */
    public val items: Array<String> get() = itemDefinitions.map { it.name }.toTypedArray()
}

/**
 * What a scan knows of the Oracle Forms module its PL/SQL belongs to, read from JSON: the names of its alerts, its
 * blocks with their items, its lists of values and its parameters. Item and parameter data types type the host
 * variables that name them; nothing here decides whether a name belongs to the form, a library or the database.
 */
public class FormsMetadata {

    public var alerts: List<String> = listOf<String>()
    public var blocks: List<Block> = listOf<Block>()
    public var lovs: List<String> = listOf<String>()

    /** The parameters of the form; empty when the metadata lists none. */
    public var parameters: List<FormsParameter> = listOf<FormsParameter>()

    /**
     * What the host variable [reference] names in the form, by the lookup names of its qualifier and name. Names compare
     * without regard to case; a name the metadata repeats matches each entry.
     */
    public fun hostVariable(reference: FormsHostVariableReference): FormsHostVariable {
        val qualifier = reference.qualifier.lookupName
        val name = reference.name.lookupName
        return when (qualifier.uppercase(Locale.ROOT)) {
            "GLOBAL" -> FormsHostVariable.Global
            "SYSTEM" -> FormsHostVariable.System(name)
            "PARAMETER" -> FormsHostVariable.Parameter(parameters.filter { it.name.equals(name, ignoreCase = true) })
            else -> {
                val matched = blocks.filter { it.name.equals(qualifier, ignoreCase = true) }
                FormsHostVariable.Item(matched, matched.flatMap { block -> block.itemDefinitions.filter { it.name.equals(name, ignoreCase = true) } })
            }
        }
    }

    public companion object {
        private val LOG = Loggers.getLogger(FormsMetadata::class.java)

        public fun loadFromFile(path: String?): FormsMetadata? {
            if (!path.isNullOrEmpty()) {
                try {
                    val mapper = ObjectMapper()
                    val formsMetadata: FormsMetadata = mapper.readValue(File(path), FormsMetadata::class.java)
                    LOG.info("Loaded Oracle Forms metadata from {}.", path)
                    return formsMetadata
                } catch (e: FileNotFoundException) {
                    LOG.warn("The metadata file {} was not found.", path, e)
                } catch (e: IOException) {
                    LOG.error("Error reading the metadata file at {}.", path, e)
                }

            }
            return null
        }
    }

}
