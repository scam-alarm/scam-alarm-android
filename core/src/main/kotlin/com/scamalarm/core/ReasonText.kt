package com.scamalarm.core

/** Which small picture goes beside a reason on the Why screen. */
enum class ReasonKind { WebLink, Money, Person, Pressure, Other }

/** A reason as the person reads it: short, plain, no jargon. */
data class Reason(val id: String, val text: String, val kind: ReasonKind)

/**
 * Plain-language reasons for the category and check ids that [MessagePipeline.reasons] returns.
 * Copy rule: say "web link", never "link" alone. Shown on the Why screen and in warnings; guardian
 * alerts (step 7) carry the same words, never the message.
 */
object ReasonText {
    /** Up to 4 reasons on a warning (spec, acceptance criteria). */
    const val MAX = 4

    private val TEXT: Map<String, Pair<String, ReasonKind>> = mapOf(
        "financial_high_risk" to ("Asks about money or investments" to ReasonKind.Money),
        "urgency_tactics" to ("Rushes you to act now" to ReasonKind.Pressure),
        "relationship_manipulation" to ("Uses love or feelings to win you over" to ReasonKind.Person),
        "location_red_flags" to ("Says they're abroad and can't meet" to ReasonKind.Person),
        "language_patterns" to ("Uses wording scammers often use" to ReasonKind.Other),
        "identity_red_flags" to ("Tells a sad story scammers often use" to ReasonKind.Person),
        "business_wealth_claims" to ("Boasts about money or business" to ReasonKind.Money),
        "payment_request_tactics" to ("Asks you to send money" to ReasonKind.Money),
        "scarcity_exclusivity" to ("Says the offer won't last" to ReasonKind.Pressure),
        "trust_building_deception" to ("Tries hard to win your trust" to ReasonKind.Person),
        "isolation_control" to ("Asks you to keep it secret" to ReasonKind.Person),
        "victim_blaming_guilt" to ("Tries to make you feel guilty" to ReasonKind.Pressure),
        "fake_emergencies" to ("Says there's an emergency" to ReasonKind.Pressure),
        "fake_invoice_scam" to ("A bill or refund you didn't expect" to ReasonKind.Money),
        "account_threat_scam" to ("Says your account will be closed" to ReasonKind.Pressure),
        "credential_phishing" to ("Asks you to log in or confirm details" to ReasonKind.WebLink),
        "gift_card_scam" to ("Asks for gift cards" to ReasonKind.Money),
        "impersonation_scam" to ("Pretends to be a company or official" to ReasonKind.Person),
        "crypto_investment_scam" to ("Offers a crypto investment" to ReasonKind.Money),
        "document_sharing_phishing" to ("A shared document you didn't expect" to ReasonKind.WebLink),
        "sextortion_scam" to ("Threatens to share private pictures" to ReasonKind.Pressure),
        "fake_job_scam" to ("A job offer that's too good to be true" to ReasonKind.Money),
        "gambling_spam" to ("Pushes gambling" to ReasonKind.Money),
        "health_scam" to ("Sells a miracle health cure" to ReasonKind.Other),
        "fake_software" to ("Offers fake computer or phone repairs" to ReasonKind.Other),
        "verification_code_theft" to ("Asks for a code sent to you" to ReasonKind.Pressure),
        "new_number_family" to ("Says it's family on a new number" to ReasonKind.Person),
        "delivery_toll_fee" to ("Asks you to pay a fee" to ReasonKind.Money),
        "bank_safe_account" to ("Asks you to move money to a \"safe\" account" to ReasonKind.Money),
        "task_job_scam" to ("Paid tasks that ask you to top up" to ReasonKind.Money),
        HeuristicMatch.IP_ADDRESS to ("A web link with no proper name" to ReasonKind.WebLink),
        HeuristicMatch.LINK_DOMAIN_MISMATCH to ("The web link goes somewhere else" to ReasonKind.WebLink),
        HeuristicMatch.DISPLAY_NAME_MISMATCH to ("The sender's name doesn't match their address" to ReasonKind.Person),
        HeuristicMatch.BLOCKLISTED_DOMAIN to ("A known scam website" to ReasonKind.WebLink),
        HeuristicMatch.BLOCKLISTED_SENDER to ("A known scam sender" to ReasonKind.Person),
        HeuristicMatch.WEB_LINK to ("Has a web link" to ReasonKind.WebLink),
    )

    /** For a category added by a later rules update before the app knows its words. */
    private val FALLBACK = "Looks like a known scam" to ReasonKind.Other

    fun of(id: String): Reason = (TEXT[id] ?: FALLBACK).let { (text, kind) -> Reason(id, text, kind) }

    fun has(id: String): Boolean = id in TEXT

    /**
     * Up to [MAX] reasons, heaviest first, each sentence once. "Has a web link" is left out when
     * a stronger web link reason is there.
     */
    fun list(ids: List<String>): List<Reason> {
        val reasons = ids.map(::of)
        val strongerLink = reasons.any { it.kind == ReasonKind.WebLink && it.id != HeuristicMatch.WEB_LINK }
        return reasons.filterNot { strongerLink && it.id == HeuristicMatch.WEB_LINK }
            .distinctBy { it.text }
            .take(MAX)
    }
}
