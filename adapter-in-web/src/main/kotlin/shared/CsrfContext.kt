package __BASE_PACKAGE__.adapter.`in`.web

import jakarta.enterprise.context.RequestScoped

@RequestScoped
class CsrfContext {
    var token: String = ""
    var nonce: String = ""
    var isNewNonce: Boolean = false
}
