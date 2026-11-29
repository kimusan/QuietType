package dk.schulz.quiettype.accessibility

object FocusedFieldSensitivity {
    private val sensitiveTerms = listOf(
        // English
        "password",
        "passwd",
        "passcode",
        "pin",
        "otp",
        "one-time",
        "one time",
        "2fa",
        "mfa",
        "totp",
        "verification code",
        "security code",
        "card number",
        "credit card",
        "debit card",
        "cvv",
        "cvc",
        "expiry",
        "expiration",
        "ssn",
        "social security",
        "bank account",
        "routing number",
        // Danish (including definite forms, which suffix the noun)
        "adgangskode",
        "adgangskoden",
        "kodeord",
        "kodeordet",
        "pinkode",
        "pinkoden",
        "engangskode",
        "engangskoden",
        "verifikationskode",
        "verifikationskoden",
        "sikkerhedskode",
        "sikkerhedskoden",
        "kortnummer",
        "kortnummeret",
        "kontonummer",
        "cpr",
        "cpr-nummer",
        "personnummer",
    )

    // Whole-word matching: "pin" must not hide the mic on "shipping",
    // "spinner", or "opinion" fields, where letters continue the word. The
    // boundaries exclude only letters and digits, so developer token
    // separators in view ids ("id/pin_input", "id/otp_code") still match
    // while English prose does not. Terms are escaped to match literally.
    private val sensitivePatterns = sensitiveTerms.map { term ->
        Regex("""(?<![a-zA-Z0-9])${Regex.escape(term)}(?![a-zA-Z0-9])""", RegexOption.IGNORE_CASE)
    }

    fun isSensitive(snapshot: FocusedFieldSnapshot): Boolean {
        if (snapshot.isPassword) return true
        val metadata = listOfNotNull(
            snapshot.className,
            snapshot.viewIdResourceName,
            snapshot.hintText,
        ).joinToString(separator = " ")
        return sensitivePatterns.any { pattern -> pattern.containsMatchIn(metadata) }
    }
}
