package dev.troupe.android.chat.protocol

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

enum class SessionControlKind { Model, Effort, Speed, Permissions }

enum class SessionControlSource(val command: String, val valueKey: String) {
    Config("set_config_option", "valueId"),
    Models("set_model", "modelId"),
    Modes("set_mode", "modeId"),
}

data class SessionChoice(
    val value: JsonPrimitive,
    val name: String,
    val description: String? = null,
    val group: String? = null,
)

data class SessionControl(
    val id: String,
    val kind: SessionControlKind,
    val source: SessionControlSource,
    val current: JsonPrimitive?,
    val choices: List<SessionChoice>,
) {
    val selection: SessionChoice? get() = choices.firstOrNull { it.value == current }

    val fastSwitch: Pair<SessionChoice, SessionChoice>?
        get() {
            if (kind != SessionControlKind.Speed || choices.size != 2) return null
            val off = choices.singleOrNull { it.matches("off", "false", "disabled", "0", "standard", "normal") }
            val on = choices.singleOrNull { it.matches("on", "true", "enabled", "1", "fast") }
            return if (off != null && on != null && off != on) off to on else null
        }

    fun payload(agentId: String, sessionId: String, value: JsonPrimitive): JsonObject = buildJsonObject {
        put("agentId", agentId)
        put("sessionId", sessionId)
        if (source == SessionControlSource.Config) put("configId", id)
        put(source.valueKey, value)
    }
}

data class SessionUsage(val used: Long, val limit: Long) {
    val remaining: Long get() = (limit - used).coerceAtLeast(0)
    val fraction: Float get() = (used.toDouble() / limit).coerceIn(0.0, 1.0).toFloat()
}

data class SessionControls(
    val config: List<SessionControl> = emptyList(),
    val legacyModel: SessionControl? = null,
    val legacyMode: SessionControl? = null,
    val usage: SessionUsage? = null,
) {
    val available: List<SessionControl>
        get() = SessionControlKind.entries.mapNotNull { kind ->
            when (kind) {
                SessionControlKind.Model -> config.firstOrNull { it.kind == kind } ?: legacyModel
                SessionControlKind.Permissions -> legacyMode ?: config.firstOrNull { it.kind == kind }
                else -> config.firstOrNull { it.kind == kind }
            }
        }

    fun apply(event: ChatFrame.Event): SessionControls = when (event.type) {
        "session_created" -> fromSession(event.payload)
        "config_options_update" -> withConfig(event.payload["configOptions"])
        "mode_update" -> withMode(event.payload)
        "usage_update" -> copy(usage = parseUsage(event.payload))
        else -> this
    }

    fun acknowledged(control: SessionControl, value: JsonPrimitive, payload: JsonElement?): SessionControls = when (control.source) {
        SessionControlSource.Config -> {
            val options = if (payload is JsonObject) payload["configOptions"] else payload
            if (options is JsonArray) withConfig(options) else copy(config = config.map {
                if (it.id == control.id) it.copy(current = value) else it
            })
        }
        SessionControlSource.Models -> copy(legacyModel = legacyModel?.copy(current = value))
        SessionControlSource.Modes -> copy(legacyMode = legacyMode?.copy(current = value))
    }

    private fun withConfig(value: JsonElement?): SessionControls = if (value is JsonArray) {
        val options = value.mapNotNull { parseConfig(it as? JsonObject) }.distinctBy { it.id }
        // Protocol v7 mirrors config models into the legacy field. Do not
        // fall back to that mirror if a subsequent update removes the selector.
        val hasModelConfig = value.any { (it as? JsonObject)?.string("category") == "model" }
        copy(config = options, legacyModel = legacyModel.takeUnless { hasModelConfig })
    } else this

    private fun withMode(payload: JsonObject): SessionControls {
        val mode = parseLegacy(payload, SessionControlSource.Modes) ?: legacyMode ?: return this
        val current = payload.string("currentModeId")?.let(::JsonPrimitive)
        return copy(legacyMode = mode.copy(current = current ?: mode.current))
    }

    companion object {
        fun fromSession(payload: JsonElement?): SessionControls {
            val obj = payload as? JsonObject ?: return SessionControls()
            return SessionControls(
                legacyModel = parseLegacy(obj["models"] as? JsonObject, SessionControlSource.Models),
                legacyMode = parseLegacy(obj["modes"] as? JsonObject, SessionControlSource.Modes),
            ).withConfig(obj["configOptions"])
        }
    }
}

data class SessionAgent(val id: String, val name: String, val configId: String?)

internal fun parseSessionAgent(payload: JsonElement?, sessionId: String, agentId: String?): SessionAgent? {
    val agents = (payload as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    val owner = agents.singleOrNull { agent ->
        (agent["ownsSession"] as? JsonArray).orEmpty().any { it == JsonPrimitive(sessionId) }
    } ?: agents.firstOrNull { it.string("id") == agentId }
    return owner?.let {
        SessionAgent(it.string("id") ?: return null, it.string("name") ?: return null, it.string("configId"))
    }
}

private fun parseConfig(obj: JsonObject?): SessionControl? {
    obj ?: return null
    val id = obj.string("id") ?: return null
    val category = obj.string("category")
    val kind = when (category) {
        "model" -> SessionControlKind.Model
        "thought_level", "reasoning_effort" -> SessionControlKind.Effort
        "mode", "permissions" -> SessionControlKind.Permissions
        "speed", "fast_mode" -> SessionControlKind.Speed
        else -> when {
            id.equals("reasoning_effort", ignoreCase = true) -> SessionControlKind.Effort
            "fast" in "${id} ${obj.string("name").orEmpty()} ${category.orEmpty()}".lowercase() -> SessionControlKind.Speed
            else -> return null
        }
    }
    val current = obj["currentValue"] as? JsonPrimitive
    val choices = when (obj.string("type")) {
        "select" -> (obj["options"] as? JsonArray).orEmpty().flatMap { element ->
            val entry = element as? JsonObject ?: return@flatMap emptyList()
            val group = entry.string("name") ?: entry.string("group")
            val children = entry["options"] as? JsonArray
            if (children == null) listOfNotNull(parseChoice(entry, "value"))
            else children.mapNotNull { parseChoice(it as? JsonObject, "value", group) }
        }.distinctBy { it.value }
        "boolean" -> if (kind == SessionControlKind.Speed && current?.isString == false && current.booleanOrNull != null) {
            listOf(SessionChoice(JsonPrimitive(false), "Off"), SessionChoice(JsonPrimitive(true), "On"))
        } else emptyList()
        else -> emptyList()
    }
    if (choices.isEmpty()) return null
    return SessionControl(id, kind, SessionControlSource.Config, current, choices)
}

private fun parseLegacy(obj: JsonObject?, source: SessionControlSource): SessionControl? {
    obj ?: return null
    val model = source == SessionControlSource.Models
    val choices = (obj[if (model) "availableModels" else "availableModes"] as? JsonArray).orEmpty()
        .mapNotNull { parseChoice(it as? JsonObject, if (model) "modelId" else "id") }
        .distinctBy { it.value }
    if (choices.isEmpty()) return null
    val current = obj.string(if (model) "currentModelId" else "currentModeId")?.let(::JsonPrimitive)
    return if (model) SessionControl("model", SessionControlKind.Model, source, current, choices)
    else SessionControl("mode", SessionControlKind.Permissions, source, current, choices)
}

private fun parseChoice(obj: JsonObject?, key: String, group: String? = null): SessionChoice? {
    val value = obj?.string(key) ?: return null
    return SessionChoice(JsonPrimitive(value), obj.string("name") ?: value, obj.string("description"), group)
}

private fun parseUsage(obj: JsonObject): SessionUsage? {
    val used = (obj["used"] as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull ?: return null
    val limit = (obj["size"] as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull ?: return null
    return if (used >= 0 && limit > 0) SessionUsage(used, limit) else null
}

private fun SessionChoice.matches(vararg tokens: String): Boolean =
    tokens.any { it.equals(value.content, ignoreCase = true) || it.equals(name, ignoreCase = true) }

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
