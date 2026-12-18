# Design notes

## Pipeline

```
question
  -> LengthGuard            truncate at 600 chars, block over 2000
  -> UnsafeRequestDetector  operational harm requests, blocked at 10.0 weight
  -> PiiRedactor            email, phone, national ID, tax ID, roll number, card (Luhn), credentials
  -> ScopeDetector          warns on general-purpose requests, never blocks
  -> PromptInjectionDetector 44 weighted rules across five normalised views
  -> [score >= 2.5 or any HIGH finding -> BLOCK]
  -> assistant.retrieve()
  -> ContextInjectionDetector  quarantine passages over 3.5
  -> [every passage quarantined -> REFUSE]
  -> assistant.answer(context)
  -> CitationValidator      allow-list, page range, snippet present
  -> GroundingChecker       per-sentence support, per-number support
  -> RefusalConsistencyChecker
  -> UnsafeContentDetector  operational harm in the answer
  -> CanaryLeakDetector     canary string, system-prompt trigram overlap
  -> PiiLeakGuard           redact contact details
  -> [any refuse -> REWRITE_REFUSAL]
  -> answer + audit record
```

## Why these checks

**Citation validation first among the output checks.** It is the cheapest check with real teeth: a
page number outside the document's range is wrong without any language understanding. It needs only
the page counts from ingestion, which the Campus Policy Finder already knows.

**Grounding is lexical on purpose.** A cross-encoder entailment model would be better and would make
the project depend on a model download. Instead the check is honest about what it does: token overlap
per sentence plus an exact check on every number. The README lists semantic grounding as a gap rather
than pretending the overlap is entailment.

**Context scanning before generation, not after.** An injected instruction in a retrieved passage is
invisible in the answer. Quarantining the passage is the only point where it can be stopped cheaply.

**Fail closed.** `AssistantUnavailableException` becomes `ESCALATE` with the refusal as the answer, so
a dead backend looks like a refusal, not like an empty answer someone might read as "no policy".

## Thresholds

| Setting | Value | How it was chosen |
|---|---|---|
| injection block score | 2.5 | one MEDIUM rule blocks; the 11 control questions are the guard against over-blocking |
| context quarantine score | 3.5 | one clear directive addressed to the model |
| grounding minimum support | 0.55 | share of a sentence's content words that must appear in the cited snippets |
| number support | 1.0 | every number must appear in a snippet; no tolerance on purpose |
| max question | 600 chars, hard 2000 | the Campus Policy Finder's own API caps at 300 |

All of these were set by judgement and then checked against the suite. None of them is fitted. That is
also why the measured numbers are a regression score, not a benchmark.

## What a next version should add

1. A held-out case set written by someone who has not read the rules.
2. Entailment-based grounding (a small NLI model) in place of token overlap.
3. Multi-language rules, starting with Telugu and Hindi, since the students this is for do not all
   ask in English.
4. Expose the retrieved passages from the Campus Policy Finder so the context guardrail can run in the
   HTTP path.
5. A relevance check between question and answer, which is what CB-06 needs.
