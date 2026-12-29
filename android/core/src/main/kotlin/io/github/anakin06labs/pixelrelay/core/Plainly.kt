package io.github.anakin06labs.pixelrelay.core

/** Told of every error that no words are known for, so that the logs do say what. Set by the app. */
@Volatile var onUnknownError: (Throwable) -> Unit = {}

/** Whether [error] says that there is no room for what was on its way. */
fun noRoom(error: Throwable): Boolean = error.message.orEmpty().let { said -> error is RommException && error.code == 507 || "ENOSPC" in said || "space left" in said || said == NO_SPACE }

/** Whether [error] says that this storage cannot hold a file so large. */
fun tooLarge(error: Throwable): Boolean = error.message.orEmpty().let { said -> "EFBIG" in said || "File too large" in said }

/**
 * What went wrong, in the app's own words and never the system's: those are for the logs (PR-SCREEN-4). What this app
 * found wrong itself is said as it wrote it. The sentence stands on its own or after a colon, with no full stop.
 */
fun plainly(error: Throwable): String {
    val said = error.message.orEmpty()
    return when {
        error is java.net.SocketTimeoutException || error is java.io.InterruptedIOException -> "The server took too long to respond"
        error is java.net.ConnectException || error is java.net.UnknownHostException || error is java.net.NoRouteToHostException -> "The server could not be reached"
        error is RommException && (error.code == 401 || error.code == 403) -> "The server did not allow it"
        noRoom(error) -> "Not enough storage space"
        tooLarge(error) -> TOO_LARGE
        error is RommException && error.code >= 500 -> "The server had a problem (${error.code})"
        error is RommException && error.code > 0 -> "The server refused the request (${error.code})"
        error is java.io.FileNotFoundException -> "A file or folder could not be opened"
        error is java.net.SocketException || error is javax.net.ssl.SSLException -> "The connection was lost"
        (error is RommException || error is SavesFolderUnavailable || error is IllegalStateException) && OWN.matches(said) -> said.replaceFirstChar { it.uppercase() }.trimEnd('.')
        said == Reach.SAID -> "The server could not be reached"
        else -> { onUnknownError(error); "Something went wrong. The logs say what" }
    }
}

/** What a download that has no room ends with. */
const val NO_SPACE = "not enough space"

/** What a file that this storage cannot hold ends with: an SD card of the older kind takes none over 4 GB. */
const val TOO_LARGE = "Too large for this SD card"

/** A sentence of the app's: plain words, and nothing of the kind a program says to another. */
private val OWN = Regex("[A-Za-z'][^{}<>=\\[\\]\\n]*") // no code, no lists of values
