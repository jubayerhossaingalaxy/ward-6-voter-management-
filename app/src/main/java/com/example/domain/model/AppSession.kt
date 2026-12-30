package com.example.domain.model

/**
 * Explicit application session boundary separating production authenticated sessions
 * from completely isolated, read-only/in-memory Guest Demo sessions.
 */
sealed interface AppSession {
    data object Unauthenticated : AppSession

    data class Demo(
        val simulatedRole: UserRole = UserRole.VIEWER,
        val startedAt: Long = System.currentTimeMillis()
    ) : AppSession

    data class Authenticated(
        val profile: UserProfileDto
    ) : AppSession
}

/**
 * Security boundary guards preventing Demo or Unauthenticated sessions from
 * accessing production Room records, Firebase Auth/Firestore metadata, or real exports.
 */
object SessionGuard {
    fun canAccessProductionData(session: AppSession): Boolean {
        return session is AppSession.Authenticated &&
            session.profile.parsedStatus == AccountStatus.ACTIVE
    }

    fun canMutateFirebase(session: AppSession): Boolean {
        return session is AppSession.Authenticated &&
            session.profile.parsedStatus == AccountStatus.ACTIVE
    }

    fun canExportRealData(session: AppSession): Boolean {
        return session is AppSession.Authenticated &&
            session.profile.parsedStatus == AccountStatus.ACTIVE
    }

    fun requireProductionAccess(session: AppSession, operation: String) {
        if (!canAccessProductionData(session)) {
            throw SecurityException(
                "অননুমোদিত অ্যাক্সেস: '$operation' শুধুমাত্র অনুমোদিত প্রোডাকশন সেশনে চালু আছে (বর্তমান সেশন: ${sessionLabel(session)})।"
            )
        }
    }

    fun sessionLabel(session: AppSession): String = when (session) {
        AppSession.Unauthenticated -> "UNAUTHENTICATED"
        is AppSession.Demo -> "DEMO_MODE(${session.simulatedRole.name})"
        is AppSession.Authenticated -> "AUTHENTICATED(${session.profile.role})"
    }
}
