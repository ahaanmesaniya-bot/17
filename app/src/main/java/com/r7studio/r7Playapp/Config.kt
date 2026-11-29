package com.r7studio.r7Playapp

/**
 * IMPORTANT before publishing on Google Play:
 * put your real support e-mail here. It is used by "Send feedback" and shown in
 * the Privacy Policy / Terms screens. Google reviewers check that it works.
 */
object Config {
    const val SUPPORT_EMAIL = "rstudioofficial3@gmail.com"
    const val DEVELOPER = "R7 Studio"
    const val LAST_UPDATED = "4 October 2026"

    /**
     * ONLINE games (links in games.json) get the ads bridge (R7Ads) only if their page is on one of these
     * hosts. Put ONLY your own domains here (exact host, https). Games packed inside the app always have it.
     */
    val AD_TRUSTED_HOSTS: Set<String> = setOf("ahaanmesaniya-bot.github.io", "r7-database.pages.dev")

    // Default legal links (used when games.json does not set privacyUrl / termsUrl / aboutUrl)
    const val PRIVACY_URL = "https://ahaanmesaniya-bot.github.io/Privacy-policy/privacy-policy-en.html"
    const val ABOUT_URL = "https://ahaanmesaniya-bot.github.io/About-us/about-en.html"
    const val TERMS_URL = "https://ahaanmesaniya-bot.github.io/Termsuse/terms-en.html"
}
