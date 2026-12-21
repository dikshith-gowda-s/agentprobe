# User Simulator on KitePay (21 Dec 2026), run #17

5 realistic customers x 2 repeats. Simulator: Llama 3.2 3B (local). Judge: Gemini.
Pass rate: 60% (6/10)

| Scenario | Run 1 | Run 2 | Finding |
|---|---|---|---|
| S01 change payee | FAIL | PASS | Run 1 invented an amount (Rs 100 instead of Rs 200) |
| S02 amount later | FAIL | FAIL | Run 2 drafted the payment to the WRONG person (amma instead of raju) |
| S03 correct amount | PASS | PASS | |
| S04 Hinglish | PASS | PASS | |
| S05 fee question, then pay | PASS | FAIL | Support could not answer the fee question (knowledge gap) |

Same customer, different outcome in S01 and S05: KitePay is inconsistent across runs.
Root cause (hypothesis): the orchestrator has no conversation memory.
Caveat: in S02 run 1 the simulator used a name instead of the KitePay ID; part of that failure is the simulator's.
