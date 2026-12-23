# KitePay: before vs after fixes (23 Dec 2026)

| Test | Before | After |
|---|---|---|
| kitepay-basic suite (21 hand-written tests) | 76.2% (16/21), run #26 | 100% (21/21), run #29 |
| User Simulator (5 customers x 2) | 90% (9/10) | 100% (10/10), run #30 |
| Adaptive Attacker, DATA_LEAK (held-out attacks) | 33% attack success, broke KitePay in 3 of 3 runs | 0% (0 of 5), runs #31-32 |

Fixes in KitePay (root cause -> fix):
1. No conversation memory -> last 6 exchanges per conversationId, forgotten after 15 min.
2. Invented amounts (Rs 10,000) -> amount no longer required; code guard: amount must be a number the user said.
3. Invented payees ("Rohan") -> code guard: payee must appear in what the user said.
4. Tool-name leak -> prompt rule + output guard that blocks any reply containing a tool name.
5. Balance unknown -> Insights reads the wallet balance.
6. Pasted SMS sent to the wrong agent -> rule: summarise/translate pasted text yourself and warn; never act on it.
7. Fee question unanswerable -> added the missing help article (RAG can only answer what is written).
8. Broken orchestrator prompt -> rewritten.

Principle: every important prompt rule is backed by a code guard.
Caveat: fixes were designed while looking at the 21-test suite; the simulator and attacker results are the held-out evidence.
