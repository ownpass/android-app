package io.github.ownpass.android

import io.github.ownpass.android.api.HttpRequest
import io.github.ownpass.android.api.HttpResponse
import io.github.ownpass.android.api.HttpTransport

/** Answers requests with the queued responses, in order, and records what was asked. */
class FakeTransport(vararg responses: HttpResponse) : HttpTransport {
    private val queue = ArrayDeque(responses.toList())
    val requests = mutableListOf<HttpRequest>()

    override fun execute(request: HttpRequest): HttpResponse {
        requests += request

        return queue.removeFirst()
    }
}

fun ok(body: String) = HttpResponse(200, body)
