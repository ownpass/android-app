package io.ownpass.android

import io.ownpass.android.api.HttpRequest
import io.ownpass.android.api.HttpResponse
import io.ownpass.android.api.HttpTransport
import io.ownpass.android.data.Account
import io.ownpass.android.data.AccountStore

/** Answers requests with the queued responses, in order, and records what was asked. */
class FakeTransport(vararg responses: HttpResponse) : HttpTransport {
    private val queue = ArrayDeque(responses.toList())
    val requests = mutableListOf<HttpRequest>()

    override fun execute(request: HttpRequest): HttpResponse {
        requests += request

        return queue.removeFirst()
    }
}

class MemoryAccountStore(private var account: Account? = null) : AccountStore {
    override fun load() = account
    override fun save(account: Account) {
        this.account = account
    }

    override fun clear() {
        account = null
    }
}

fun ok(body: String) = HttpResponse(200, body)

fun token(value: String = "token") = ok("""{"access_token":"$value"}""")
