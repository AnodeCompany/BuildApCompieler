package app.gemmachat

import java.util.UUID

enum class ApiType(val label: String, val defaultUrl: String) {
    GEMINI("Gemini / Gemma", "https://generativelanguage.googleapis.com/v1beta"),
    OPENAI("OpenAI-совместимый", "https://api.openai.com/v1")
}

data class Provider(
    val id: String,
    val name: String,
    val type: ApiType,
    val baseUrl: String,
    val apiKey: String,
    val models: List<String>,
)

data class ModelSel(val providerId: String, val model: String)

data class Msg(
    val id: String,
    val role: String, // "user" | "model"
    val text: String,
    val ts: Long,
    val error: Boolean = false,
)

data class Chat(
    val id: String,
    val title: String,
    val created: Long,
    val updated: Long,
    val messages: List<Msg>,
)

fun newId(): String = UUID.randomUUID().toString()

fun defaultProvider() = Provider(
    id = "gemma",
    name = "Gemma",
    type = ApiType.GEMINI,
    baseUrl = ApiType.GEMINI.defaultUrl,
    apiKey = "",
    models = listOf("gemma-3-27b-it", "gemma-3-12b-it", "gemma-3-4b-it"),
)
