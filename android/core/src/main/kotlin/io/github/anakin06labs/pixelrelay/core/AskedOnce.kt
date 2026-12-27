package io.github.anakin06labs.pixelrelay.core

/**
 * The server, as asked during one look (PR-SYNC-6). A list it gave is not asked for again while nothing has been changed there
 * by this app: every emulator goes by the same one. Anything sent, and the next question is asked anew. What a save, a state
 * or a game holds is never kept, only lists. For one look and no longer: what another device does is seen by the next.
 */
class AskedOnce(private val inner: HttpTransport) : HttpTransport {
    private val given = java.util.concurrent.ConcurrentHashMap<String, HttpResponse>()

    override fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpResponse {
        if (method != "GET") {
            // Before and after: an answer that crossed with the change may be of either side of it.
            given.clear()
            return try { inner.send(method, url, headers, body) } finally { given.clear() }
        }
        if ("/content" in url) return inner.send(method, url, headers, body)
        given[url]?.let { return it }
        return inner.send(method, url, headers, body).also { if (it.code == 200) given[url] = it }
    }

    /** An answer that could not be used is not gone by again: it is the trouble of one emulator only (PR-SAFE-6). */
    fun forget() = given.clear()

    override fun download(url: String, headers: Map<String, String>, from: Long, into: (Boolean) -> java.io.OutputStream, progress: (Long) -> Unit): Int = inner.download(url, headers, from, into, progress)
}
