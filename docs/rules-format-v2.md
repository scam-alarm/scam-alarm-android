# Rules file, format 2

The phone's rules file. The backend publishes it signed. The phone checks it before using it.

```json
{
  "format": 2,
  "version": 12,
  "published_at": "2026-12-09T10:00:00Z",
  "thresholds": { "medium": 40, "high": 80 },
  "categories": [
    { "id": "gift_card_scam", "weight": 50, "description": "...", "hard_signal": true, "keywords": ["gift cards", "..."] }
  ],
  "mobile_profile": {
    "repeat_hit_factor": 0.5,
    "category_cap_factor": 2,
    "soft_cap": 70,
    "display_cap": 100,
    "hard_signal_heuristics": ["link_ip_found", "link_domain_mismatch", "blocklisted_domain", "blocklisted_sender", "web_link"],
    "demoted_phrases": { "can you help": 0, "wedding": 0 },
    "loose_matching": { "enabled": true, "factor": 0.75, "extra_window": 3 }
  },
  "blocklist": { "domains": ["royalmail-redeliver.info"], "senders": ["+447700900123"] }
}
```

## How the phone scores (mobile mode)

- A keyword counts once, as a whole word. Duplicate keywords count once.
- **Loose matching** (Jon, 10 Dec 2026): scammers reword, so a keyword the exact check misses can still match:
  - its main words in any order, within (main words + `extra_window`) words of each other, in one sentence;
  - small words (the, to, it…) are skipped; me/my/you/your/us/our are not;
  - simple endings are ignored (codes/coded → code, paid → pay, sent → send);
  - not when "don't", "never", "not" or "no" comes in the 3 words before;
  - never for a phrase with one main word ("help me with"), or fewer than two words besides me/you ("you will get");
  - never for turned-down chat words; never twice for the same words in one category ("gift card" / "gift cards").

  A loose match adds `factor` (75%) of the weight and always follows the half-weight / 2x cap rule, even in hard-signal categories.
- The first keyword found in a category adds the category's full weight. Each extra one adds `repeat_hit_factor` (half) of it. A category never adds more than `category_cap_factor` (2x) its weight. **Exception:** in a `hard_signal` category (money, codes, logins), every keyword adds the full weight with no cap, as in the extension (Jon, 10 Dec 2026).
- A demoted phrase adds its own weight instead (0 means it is ignored). It never counts as a repeat hit and never as a hard signal.
- An IP address adds 30.
- A blocklisted web domain (the domain itself or any subdomain) or a blocklisted sender adds the high threshold, so the message is high.
- **Hard signal** means a match in a `hard_signal` category, or one of the `hard_signal_heuristics`. Without one, the score stops at `soft_cap` (70), so the most it can reach is medium.
- The level comes from the raw score. The score shown to people is capped at `display_cap` (100).

The Chrome extension's scoring (extension mode) is unchanged and still uses the format 1 file.

## Update checks (RuleUpdateValidator)

The phone keeps its last good file and refuses a new one if:

- the signature is wrong (ECDSA P-256, SHA-256, over the file's exact bytes; signature in base64, raw r||s or DER);
- the file can't be read, or it is not format 2;
- the version is not higher than the current one;
- any of the 16 required categories is missing;
- the keyword count drops by more than 20%;
- the thresholds aren't 0 < medium < high;
- a weight is outside 1 to 100, a category has no keywords, or a keyword is blank, padded or not lowercase;
- the mobile profile numbers don't make sense (for example, a soft cap at or above high).

To roll back, publish an old file again with a new, higher version number.

## Proposals

A proposal is a list of changes. The AI agent or Jon writes it. Jon approves it before it is published.

```json
{ "id": "2026-12-15-toll-texts", "summary": "...", "source": "agent",
  "changes": [
    { "op": "add_keywords", "category": "impersonation_scam", "keywords": ["unpaid road toll"] },
    { "op": "remove_keywords", "category": "identity_red_flags", "keywords": ["captain"] },
    { "op": "set_weight", "category": "urgency_tactics", "weight": 20 },
    { "op": "add_category", "category": "task_job_scam", "weight": 40, "hard_signal": true, "description": "...", "keywords": ["..."] },
    { "op": "demote", "phrase": "nhs", "weight": 10 },
    { "op": "blocklist_add", "domains": ["bad.example"], "senders": [] },
    { "op": "blocklist_remove", "domains": ["bad.example"], "senders": [] }
  ] }
```

Keywords are cleaned when they are applied: trimmed, spaces collapsed, lowercased.
