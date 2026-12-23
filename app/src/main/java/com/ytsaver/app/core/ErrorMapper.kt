package com.ytsaver.app.core

import android.content.Context
import com.ytsaver.app.R
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

data class FriendlyError(
    val userMessage: String,
    val technicalDetails: String? = null
)

object ErrorMapper {

    fun map(context: Context, throwable: Throwable?): FriendlyError {
        val raw = buildString {
            var cur = throwable
            while (cur != null) {
                if (!cur.message.isNullOrBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(cur.message)
                }
                cur = cur.cause
            }
        }
        val lower = raw.lowercase()

        val message = when {
            throwable is UnknownHostException ||
                throwable is SocketTimeoutException ||
                throwable is IOException && lower.contains("network") ||
                lower.contains("unable to resolve host") ||
                lower.contains("failed to connect") ||
                lower.contains("network is unreachable") ||
                lower.contains("temporary failure in name resolution") ||
                lower.contains("timed out") -> {
                context.getString(R.string.err_no_internet)
            }

            lower.contains("sign in to confirm your age") ||
                lower.contains("age-restricted") ||
                lower.contains("age gate") ||
                lower.contains("login required") ||
                lower.contains("cookies-from-browser") ||
                lower.contains("members-only") -> {
                context.getString(R.string.err_age_restricted)
            }

            lower.contains("video unavailable") ||
                lower.contains("private video") ||
                lower.contains("has been removed") ||
                lower.contains("account associated with this video") ||
                lower.contains("this video is not available") ||
                lower.contains("http error 404") ||
                lower.contains("copyright") -> {
                context.getString(R.string.err_video_unavailable)
            }

            lower.contains("http error 403") ||
                lower.contains("nsig") ||
                lower.contains("signature extraction failed") ||
                lower.contains("unable to extract") ||
                lower.contains("sabr") -> {
                context.getString(R.string.err_engine_update_needed)
            }

            lower.contains("unsupported url") ||
                lower.contains("is not a valid url") -> {
                context.getString(R.string.err_unsupported_url)
            }

            else -> {
                val shortRaw = raw.lines().firstOrNull { it.isNotBlank() }
                    ?.take(140)
                    ?: throwable?.javaClass?.simpleName
                    ?: "Unknown error"
                context.getString(R.string.err_generic, shortRaw)
            }
        }

        return FriendlyError(
            userMessage = message,
            technicalDetails = raw.ifBlank { null }
        )
    }
}
