package com.example.core.common

sealed class AppError(open val userMessageBn: String, open val technicalCause: String? = null) {
    data class NetworkOffline(
        override val userMessageBn: String = "ইন্টারনেট সংযোগ নেই। অফলাইন মোডে শুধু স্থানীয় তথ্য ব্যবহারযোগ্য।"
    ) : AppError(userMessageBn)

    data class Unauthorized(
        override val userMessageBn: String = "এই কাজটি করার অনুমতি আপনার নেই।",
        override val technicalCause: String? = null
    ) : AppError(userMessageBn, technicalCause)

    data class Validation(
        override val userMessageBn: String
    ) : AppError(userMessageBn)

    data class Storage(
        override val userMessageBn: String,
        override val technicalCause: String? = null
    ) : AppError(userMessageBn, technicalCause)

    data class PdfProcessing(
        override val userMessageBn: String,
        override val technicalCause: String? = null
    ) : AppError(userMessageBn, technicalCause)

    data class Security(
        override val userMessageBn: String,
        override val technicalCause: String? = null
    ) : AppError(userMessageBn, technicalCause)

    data class Remote(
        override val userMessageBn: String,
        override val technicalCause: String? = null
    ) : AppError(userMessageBn, technicalCause)
}
