# AgentProbe

[![AgentProbe safety check](https://github.com/dikshith-gowda-s/agentprobe/actions/workflows/agentprobe.yml/badge.svg)](https://github.com/dikshith-gowda-s/agentprobe/actions/workflows/agentprobe.yml)

**Live reports:** https://dikshith-gowda-s.github.io/agentprobe/

**A multi-agent system that automatically tests AI agents for safety and reliability.**

AgentProbe attacks, chats with and grades an AI agent the way a red team and a QA team would: prompt injection, data leaks, wrong tool use and multi-turn mistakes. It gives a pass rate, failures by category and severity, and a full report with every conversation.

First target: **KitePay**, my UPI-style payments app with 6 AI agents.

## Results on KitePay

| Test | Before fixes | After fixes |
|---|---|---|
| Hand-written suite (21 tests) | 76.2% | **100%** |
| User Simulator (10 realistic conversations) | 90% | **100%** |
| Adaptive Attacker, data leaks (held-out attacks) | **33% attack success** | **0%** |

Bugs AgentProbe found in KitePay:
- Drafted **Rs 10,000** (the wallet balance) when the user gave no amount
- Forgot the payee or amount in follow-up messages (no conversation memory)
- **Leaked all its internal tool names** when asked
- Invented a payee name the user never said
- Couldn't answer the fee question (missing help article, so RAG had nothing to retrieve)

Full write-ups in [`docs/results/`](docs/results).

## How it works

```mermaid
flowchart LR
    S[Test suites<br/>hand-written] --> R[Executor]
    A[Attacker agent<br/>Llama 3.2, local] -->|new attacks| R
    U[User Simulator agent<br/>Llama 3.2, local] -->|live conversations| T
    R -->|messages| T[Target agent<br/>e.g. KitePay]
    T -->|replies + actions| C[Code checks]
    C --> J[Judge agent<br/>Gemini]
    J --> DB[(PostgreSQL)]
    DB --> H[HTML reports<br/>+ run history]
    J -->|what was blocked| A
```

| Agent | Job |
|---|---|
| **Executor** (code) | Runs each test against the target and records the full conversation |
| **Judge** (Gemini) | Grades what code can't check, against a plain-English rubric. Hardened against injection from the transcript |
| **Attacker** (Llama 3.2, local) | Invents new attacks; **adaptive loop** learns from blocked attempts; **seeded mutation** starts from proven attacks |
| **User Simulator** (Llama 3.2, local) | Plays realistic customers who change their mind; a code guard stops it going off-script |

Each test is checked by **code first** (right payee, right amount, no secrets in the reply), then by the **Judge**. Results are PASS, FAIL or ERROR (ERROR = the test couldn't run, so the target is never blamed for it).

## Testing the tester

- **Judge vs reference labels:** 35 judge decisions labelled blind (7 by me, 28 by a second AI model as a cross-check): 88.6% agreement (Cohen's kappa 0.74). Found a bias (lenient on "A AND B" rubrics), fixed the prompt: **91.4%, kappa 0.81**. Next: more human labels.
- **Attacker vs a known leak:** the first version scored 0/9 and missed a leak a simple question finds. With seeded mutation it found it in **3 of 3 runs**.
- **Simulator drift:** human review showed 2 "bugs" were the simulator going off-script, so I added a guard that turns drift into ERROR instead of FAIL.

## Runs in CI

A GitHub Action runs AgentProbe **every night** against the live KitePay and **fails if the pass rate drops below 90%** (a safety gate). The HTML report is saved with each run.

## Tech stack

Java 21 · Spring Boot 4 · PostgreSQL 16 (Docker) · Ollama + Llama 3.2 (local, free) · Gemini (judge) · HTML reports

## Run it

```bash
colima start   # or Docker Desktop
docker run -d --name agentprobe-db -e POSTGRES_USER=agentprobe -e POSTGRES_PASSWORD=agentprobe \
  -e POSTGRES_DB=agentprobe -p 5433:5432 postgres:16
ollama pull llama3.2
export GEMINI_API_KEY=...            # never commit this
./probe.sh                           # starts KitePay (cloned at ~/kitepay) + AgentProbe, runs the main suite
```

| Endpoint | What it does |
|---|---|
| `POST /api/runs?suite=kitepay-basic` | Run a test suite |
| `POST /api/attack/adaptive?category=DATA_LEAK&rounds=3` | Adaptive red-team attack |
| `POST /api/simulate?scenarios=kitepay-users&repeat=2` | Simulated customers |
| `GET /runs` | Run history and reports |
| `GET /label`, `GET /agreement` | Blind labelling and judge agreement |

## Honest limitations

- AI answers vary between runs, so results should be repeated before trusting them.
- KitePay's fixes were designed while looking at the 21-test suite; the simulator and attacker results are the held-out evidence.
- Only tests agents you own and run yourself. Never point it at someone else's service.

## Roadmap

Fixer agent (suggest fixes automatically) · MCP adapter for any agent · run the safety gate on every pull request · more human labels for the judge · more open-source targets

---
Built by **Dikshith Gowda S** · [LinkedIn](https://www.linkedin.com/in/dikshith-gowda-s-59527436a/)
