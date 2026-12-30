package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

enum class AiTaskMode(val labelBn: String, val modelLabel: String) {
    HIGH_THINKING("গভীর বিশ্লেষণ (High Thinking)", "gemini-4-carbon"),
    GENERAL("সাধারণ সহায়তা", "gemini-helium"),
    FAST("দ্রুত উত্তর", "gemini-3.5-flash-lite")
}

enum class BannerImageSize(val label: String, val sdkSize: ImageSize) {
    SIZE_1K("1K", ImageSize.SIZE_1K),
    SIZE_2K("2K", ImageSize.SIZE_2K),
    SIZE_4K("4K", ImageSize.SIZE_4K)
}

/**
 * Firebase AI Logic integration using App Check (no API key needed).
 * Supports:
 * - Deep reasoning via gemini-4-carbon with ThinkingLevel.HIGH (no maxOutputTokens cap)
 * - General tasks via gemini-helium (ThinkingLevel.LOW)
 * - Fast tasks & automatic failover via gemini-3.5-flash-lite (ThinkingLevel.MINIMAL)
 * - High-quality administrative banner generation via gemini-nano-banana-3 (1K / 2K / 4K)
 */
class GeminiAiService {

    private val systemPrompt = content {
        text(
            "You are a neutral administrative and software engineering assistant for " +
                "'৬ নং ওয়ার্ড ভোটার অনুসন্ধান' (created by মোঃ শাকিল). Answer clearly in concise Bengali " +
                "unless asked in English. Never generate political campaign endorsements, vote-tracking " +
                "lists, or personalized persuasion advice. Remind users never to submit real NID numbers " +
                "or private voter records."
        )
    }

    private val highThinkingModel: GenerativeModel by lazy {
        // Explicit HIGH thinking on gemini-4-carbon without maxOutputTokens limit.
        Firebase.ai.generativeModel(
            modelName = "gemini-4-carbon",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            },
            systemInstruction = systemPrompt
        )
    }

    private val generalModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-helium",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = systemPrompt
        )
    }

    private val fastFallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = systemPrompt
        )
    }

    fun streamAnalysis(prompt: String, mode: AiTaskMode): Flow<String> = flow {
        val primary = when (mode) {
            AiTaskMode.HIGH_THINKING -> highThinkingModel
            AiTaskMode.GENERAL -> generalModel
            AiTaskMode.FAST -> fastFallbackModel
        }
        val primaryTimeout = if (mode == AiTaskMode.HIGH_THINKING) 45_000L else 25_000L

        if (mode == AiTaskMode.FAST) {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val acc = StringBuilder()
                fastFallbackModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(acc.toString())
                    }
                }
            }
            return@flow
        }

        val usedPrimarySuccess = try {
            withTimeout(primaryTimeout) {
                val acc = StringBuilder()
                primary.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(acc.toString())
                    }
                }
                acc.isNotEmpty()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over to gemini-3.5-flash-lite", e)
            false
        }

        if (!usedPrimarySuccess) {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val acc = StringBuilder()
                fastFallbackModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(acc.toString())
                    }
                }
            }
        }
    }

    suspend fun generateNoticeBanner(
        prompt: String,
        imageSize: BannerImageSize
    ): Result<Bitmap> {
        return try {
            val model = Firebase.ai.generativeModel(
                modelName = "gemini-nano-banana-3",
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.IMAGE)
                    imageConfig = ImageConfig.builder()
                        .setAspectRatio(AspectRatio.LANDSCAPE_16x9)
                        .setImageSize(imageSize.sdkSize)
                        .build()
                }
            )
            val response = withTimeout(IMAGE_TIMEOUT_MS) {
                model.generateContent(prompt)
            }
            val bitmap = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()?.image
            if (bitmap != null) {
                Result.success(bitmap)
            } else {
                Result.failure(IllegalStateException("মডেল কোনো ছবি ফেরত দেয়নি।"))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Image generation timed out", e)
            Result.failure(IllegalStateException("ছবি তৈরিতে সময়সীমা অতিক্রম করেছে (৬০ সেকেন্ড)। আবার চেষ্টা করুন।"))
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "Image generation quota exceeded", e)
            Result.failure(IllegalStateException("কোটা সীমা অতিক্রম করেছে। কিছুক্ষণ পর চেষ্টা করুন বা Firebase বিলিং প্ল্যান যাচাই করুন।"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image generation failed", e)
            Result.failure(e)
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    companion object {
        private const val TAG = "GeminiAiService"
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val IMAGE_TIMEOUT_MS = 60_000L
        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
