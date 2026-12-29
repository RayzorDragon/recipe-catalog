package io.github.rayzordragon.recipecatalog.service

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaMessage
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import io.github.rayzordragon.recipecatalog.data.IngredientText
import io.github.rayzordragon.recipecatalog.data.RecipeText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.time.Duration

private val log = LoggerFactory.getLogger("io.github.rayzordragon.recipecatalog.Translation")

/**
 * Translates with Claude through the Claude API. The model gets no tools, so
 * all a recipe's text could ever change is its own translation. Recipe text
 * stays out of the log.
 */
class ClaudeRecipeTranslator(private val client: AnthropicClient) : RecipeTranslator {

    override suspend fun translate(text: RecipeText, from: String, to: String): TranslatorAnswer = withContext(Dispatchers.IO) {
        try {
            answerOf(client.beta().messages().create(request(text, from, to)))
        } catch (e: AnthropicServiceException) {
            log.warn("Claude turned down a translation: {} {}", e.statusCode(), e.type().orElse(null))
            // Errors aren't billed.
            TranslatorAnswer.Unavailable()
        } catch (e: AnthropicException) {
            // Only the kind of failure: a message could repeat the request.
            log.warn("Couldn't get a translation from Claude: {}", e.javaClass.simpleName)
            // Claude may have answered, and billed it, without the answer getting here.
            TranslatorAnswer.Unavailable(ESTIMATED_COST_MICROS)
        }
    }

    private fun request(text: RecipeText, from: String, to: String): MessageCreateParams = MessageCreateParams.builder()
        .model(MODEL)
        .maxTokens(MAX_TOKENS)
        .system(translationInstructions(from, to))
        .addUserMessage(Json.encodeToString(TextJson.of(text)))
        .outputConfig(
            BetaOutputConfig.builder()
                .effort(BetaOutputConfig.Effort.MEDIUM)
                .format(BetaJsonOutputFormat.builder().schema(SCHEMA).build())
                .build(),
        )
        // If the model's safety check declines a recipe by mistake, another Claude model tries it.
        .fallbacksDefault()
        .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
        .build()

    private fun answerOf(message: BetaMessage): TranslatorAnswer {
        val stop = message.stopReason().orElse(null)
        val cost = costOf(message)
        log.info("Claude answered a translation: {} tokens in, {} out, {}", message.usage().inputTokens(), message.usage().outputTokens(), stop)
        return when (stop) {
            BetaStopReason.END_TURN -> parsed(message, cost)
            BetaStopReason.SCHEMA_ENFORCEMENT_FAILED -> TranslatorAnswer.Unusable(cost)
            // Declined, or cut off at the limit, which would only happen again.
            else -> TranslatorAnswer.Unavailable(cost)
        }
    }

    private fun parsed(message: BetaMessage, cost: Long): TranslatorAnswer {
        val json = message.content().mapNotNull { it.text().orElse(null)?.text() }.lastOrNull() ?: return TranslatorAnswer.Unusable(cost)
        return try {
            TranslatorAnswer.Translated(Json.decodeFromString<TextJson>(json).toText(), cost)
        } catch (_: SerializationException) {
            TranslatorAnswer.Unusable(cost)
        }
    }

    /**
     * What [message] cost, in millionths of a US dollar. When a model declined
     * and another took over, every one that ran is billed at its own price.
     */
    private fun costOf(message: BetaMessage): Long {
        val usage = message.usage()
        val attempts = usage.iterations().orElse(emptyList())
        if (attempts.isEmpty()) return cost(message.model().asString(), usage.inputTokens(), usage.outputTokens())
        return attempts.sumOf { cost(it.model().orElse(null)?.asString().orEmpty(), it.inputTokens(), it.outputTokens()) }
    }

    /** Nothing is cached, so there are only input and output tokens. A price in dollars per million tokens is one in micros per token. */
    private fun cost(model: String, inputTokens: Long, outputTokens: Long): Long {
        val (input, output) = when {
            model.startsWith("claude-sonnet-5") -> 2 to 10
            model.startsWith("claude-opus") -> 5 to 25
            // One that isn't expected: the highest price there is, so spending is never put too low.
            else -> 10 to 50
        }
        return inputTokens * input + outputTokens * output
    }

    companion object {
        private const val MODEL = "claude-sonnet-5-6"

        /** Room for [MAX_TRANSLATED_CHARACTERS] in a wordier language, and for the model's thinking. */
        private const val MAX_TOKENS = 16_000L

        /** Uses the key in `ANTHROPIC_API_KEY`. Null, so nothing can be translated, unless it's set. */
        fun fromEnvironment(env: (String) -> String? = System::getenv): ClaudeRecipeTranslator? {
            val key = env("ANTHROPIC_API_KEY")?.trim()?.ifEmpty { null } ?: return null
            return ClaudeRecipeTranslator(clientBuilder().apiKey(key).build())
        }

        /**
         * For running on a developer's computer: whatever the SDK finds there,
         * which is `ANTHROPIC_API_KEY` or a sign-in with Anthropic's `ant` tool.
         */
        fun forDeveloper(): ClaudeRecipeTranslator = ClaudeRecipeTranslator(clientBuilder().fromEnv().build())

        private fun clientBuilder(): AnthropicOkHttpClient.Builder =
            AnthropicOkHttpClient.builder().timeout(Duration.ofMinutes(2)).maxRetries(1)
    }
}

/** [RecipeText] as the model reads and writes it. */
@Serializable
private data class TextJson(
    val title: String,
    val ingredients: List<IngredientJson>,
    val steps: List<String>,
    val equipment: List<String>,
    val notes: String?,
) {
    fun toText() = RecipeText(title, ingredients.map { IngredientText(it.name, it.note) }, steps, equipment, notes)

    companion object {
        fun of(text: RecipeText) =
            TextJson(text.title, text.ingredients.map { IngredientJson(it.name, it.note) }, text.steps, text.equipment, text.notes)
    }
}

@Serializable
private data class IngredientJson(val name: String, val note: String?)

/** The JSON schema of [TextJson], which the API holds the answer to. */
private val SCHEMA: BetaJsonOutputFormat.Schema = run {
    val text = mapOf("type" to "string")
    val textOrNull = mapOf("type" to listOf("string", "null"))
    fun listOfItems(items: Map<String, Any>) = mapOf("type" to "array", "items" to items)
    fun objectOf(vararg fields: Pair<String, Map<String, Any>>) = mapOf(
        "type" to "object",
        "properties" to mapOf(*fields),
        "required" to fields.map { it.first },
        "additionalProperties" to false,
    )
    val recipe = objectOf(
        "title" to text,
        "ingredients" to listOfItems(objectOf("name" to text, "note" to textOrNull)),
        "steps" to listOfItems(text),
        "equipment" to listOfItems(text),
        "notes" to textOrNull,
    )
    BetaJsonOutputFormat.Schema.builder().putAllAdditionalProperties(recipe.mapValues { JsonValue.from(it.value) }).build()
}
