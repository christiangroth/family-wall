package de.chrgroth.familywall.adapter.`in`.web

import jakarta.enterprise.context.RequestScoped

@RequestScoped
class CsrfContext {
    var token: String = ""
    var nonce: String = ""
    var isNewNonce: Boolean = false
}
