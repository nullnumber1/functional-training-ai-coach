# R1. Choosing an AI provider and model

Date: 2026-12-05. Status: research (source review only), no test requests. Prices are per 1M tokens in USD. Verification with a real request is deferred to R2.

## 1. Recommendation

- **Default provider:** direct Anthropic API (pay-as-you-go) through an OpenAI SDK compatibility layer: `https://api.anthropic.com/v1/` + `/chat/completions`. The client remains OpenAI-compatible.
- **Primary model:** `claude-opus-5-5`: the best reasoning quality available at $4/$20, ≈ $0.17 per generation.
- **Fallback model:** `claude-sonnet-5-5`: the same key and schema, 2× cheaper and faster. Suitable on 429/5xx/timeouts and for a quick in-gym mode.
- **Optional backup for a vendor outage:** an OpenRouter key with `openai/gpt-6.2-sol`, `require_parameters: true`.
- **What not to use:** OpenCode Go does not fit — its plan is limited to coding-agent traffic. OpenCode Zen serves Claude, GPT and Gemini outside OpenAI `/chat/completions`, so for this client it is usable only with open models.

Important: the Anthropic compatibility layer accepts `response_format` **only** as `json_schema` with `strict: true`. The values `json_object` and `text` return 400. Prompt caching is **not supported** through this layer, `reasoning_effort` is ignored, and `thinking: adaptive` returns 400. The documentation itself describes the layer as a tool "for testing and comparison", not a production solution ([Anthropic: OpenAI SDK compatibility](https://platform.claude.com/docs/en/api/openai-sdk)). At the project's volume this is acceptable. If caching, `effort` control or explicit `refusal` handling is needed, a second adapter for the native `/v1/messages` with `output_config.format` is required.

## 2. Model comparison

07.12: following R2 (#18), Sonnet 5.5 was selected as the default; Opus 5.5 is available through the model setting.

Assumptions for the estimate: 15k input tokens, 2.5k visible output plus about 3k reasoning tokens, which are billed as output. Total ≈ 5.5k output tokens, no cache.

| Model (id) | JSON Schema | Input/output price | ≈ $ per generation | Latency (estimate) | Notes |
|---|---|---|---|---|---|
| Claude Opus 5.5 (`claude-opus-5-5`) | Native `output_config.format`; `json_schema` strict in the compat layer | $4 / $20 (cache $0.20) | **0.17** | 30–60 s | Reasoning always on, default effort `medium` |
| Claude Sonnet 5.5 (`claude-sonnet-5-5`) | Same | $2 / $10 (cache $0.10) | **0.085** | 20–40 s | Best balance of price and speed |
| OpenAI GPT-6.2 Sol (`gpt-6.2-sol`) | Native strict `json_schema` (Structured Outputs) | $2 / $10 (cache $0.10); >272k ×2 | **0.085** | 20–40 s | 30-day retention |
| Google Gemini 4 Carbon (`gemini-4-carbon`) | Native; `response_format` via OpenAI-compat | $4 / $20 (cache $0.20) | **0.17** | 30–60 s | Google's flagship reasoning model; the free tier trains models on data |
| Qwen3.8 Max (`qwen3.8-max`) | Not confirmed, check in R2 | $2 / $6 (via Zen) | **0.063** | ? | OpenAI-compat via Zen |
| DeepSeek V4 Pro (`deepseek-v4-pro`) | **Only `json_object`**, no schema | $0.66–1.32 / $1.98–3.96 | **0.02–0.04** | ? | Half price at night; a validator and retry are needed |
| For reference: Claude Haiku 5.5 | Like other Claude models | $0.10 / $0.50 | 0.004 | 5–15 s | For auxiliary tasks, not for workout programming |

Prices are taken from [Anthropic pricing](https://platform.claude.com/docs/en/about-claude/pricing), [OpenAI pricing](https://developers.openai.com/api/docs/pricing), [Gemini pricing](https://aistudio.google.com/docs/pricing), [DeepSeek pricing](https://api-docs.deepseek.com/quick_start/pricing), [DeepSeek JSON mode](https://api-docs.deepseek.com/guides/json_mode) and [OpenCode Zen](https://opencode.ai/docs/zen/). Latency is an expert estimate; it is to be measured in R2.

Claude's JSON Schema restrictions: `minimum`/`maximum`, `minItems`/`maxItems` (except 0 and 1), `pattern`, `minLength` and `type` as an array are not supported. These restrictions are checked locally. The grammar is compiled on the first request and cached for 24 hours ([Structured outputs](https://platform.claude.com/docs/en/build-with-claude/structured-outputs)).

## 3. Monthly cost (3 workouts per week)

Volume: about 13 workouts per month × 3 calls = **39 calls** at 15k/5.5k. Add about **2.6 journal rewrites** at 30k/4k.

| Model | Workout calls | Journal | **Total per month** |
|---|---|---|---|
| Opus 5.5 | $6.6 | $0.5 | **≈ $7** |
| Sonnet 5.5 / GPT-6.2 Sol | $3.3 | $0.3 | **≈ $3.6** |
| Gemini 4 Carbon | $6.6 | $0.5 | **≈ $7** |
| DeepSeek V4 Pro | $1.5 | $0.1 | **≈ $1.6** |

Stable-prefix caching (system prompt, catalog, equipment, about 10k tokens) would reduce the Opus cost by about 20%, i.e. less than $1.5 per month. At this volume it is not a reason to leave the compat layer. Intermediaries add a fee: OpenRouter charges 5.5% when buying credits, Zen charges 4.6% + $0.31 per top-up.

## 4. Providers and billing

| Option | Personal use | json_schema | Caching | Data retention | Fee | Key on phone |
|---|---|---|---|---|---|---|
| **Anthropic directly** | Yes, regular API | Yes (compat: strict only) | Not in the compat layer, available in the native API | Deletion within 30 days ([privacy](https://privacy.claude.com/en/articles/7996866-how-long-do-you-store-commercial-api-data)) | 0 | Separate workspace and key with a spending limit |
| OpenAI directly | Yes | Yes, native strict | Automatic | 30 days | 0 | Project key with a limit |
| Gemini API | Yes; the free tier trains models on data | Yes, including via [OpenAI-compat](https://aistudio.google.com/docs/openai) | Implicit and `cached_content` | Paid tier: data is not used for training | 0 | Key restricted by API |
| OpenRouter | Yes | Yes, but strictness depends on the provider; `require_parameters: true` is needed ([docs](https://openrouter.ai/docs/features/structured-outputs)) | Claude via `cache_control`, others automatically ([docs](https://openrouter.ai/docs/features/prompt-caching)) | ZDR and `data_collection: deny` can be enabled | 5.5% on credits ([FAQ](https://openrouter.ai/docs/faq)) | Credit limit per key; one key for all vendors |
| OpenCode Zen | No explicit prohibition | Claude only via `/anthropic/v1/messages`, GPT via `/responses`, Gemini via a Google endpoint; only Qwen, DeepSeek, Kimi, GLM and MiniMax use `/chat/completions` | Available | Most providers do not retain data; OpenAI 30 days, Google up to 55 days; free models train on data | 4.6% + $0.31 | Top-up balance |
| OpenCode Go | **No**: "designed for OpenCode and other coding agents"; coding traffic and a custom user agent are required ([docs](https://opencode.ai/docs/go/)) | — | — | — | $10–40 per month | — |

Key security: the key lives in the Keystore, but at request time it is still present in the app's memory. The main protection is therefore limited damage in case of a leak: a separate workspace or project with a monthly spending limit (for example, $20) and the ability to revoke the key quickly. Do not log the key and do not let it enter backups (`allowBackup=false` or exclude the file from backups).

## 5. LLM integration practices

| Practice | How it is applied |
|---|---|
| **Structured outputs + validation and repair** ([Anthropic](https://platform.claude.com/docs/en/build-with-claude/structured-outputs), [OpenAI](https://platform.openai.com/docs/guides/structured-outputs)) | Strict schema plus local checks: exercise ids from the catalog, rep and weight ranges, injury constraints. On error, one retry with the error text, then switch to the fallback model |
| **Checking `finish_reason`** | `length` means truncated JSON: raise `max_tokens` to 8–16k allowing for reasoning. Do not parse a refusal (`refusal`) |
| **Prompt versioning** | Prompts and schema are kept in the repository with `prompt_version`; the version is written into every saved workout |
| **Evals: golden set** ([Anthropic, Demystifying evals, 2026](https://www.anthropic.com/engineering/demystifying-evals-for-ai-agents)) | 15–30 scenarios from real history: injury, a missed week, new equipment, "too hard". Deterministic checks: schema, catalog, volume, prohibitions |
| **LLM-as-judge** | Rubric: progression, muscle-group balance, feedback and injuries. The judge is a different model (for example, GPT-6.2 Sol evaluates Opus); spot-check against manual evaluation |
| **Context engineering and compaction** ([Anthropic](https://www.anthropic.com/engineering/effective-context-engineering-for-ai-agents)) | Already built in: the last 10 workouts in full, an exercise summary, a coach journal instead of full history. The catalog is filtered by equipment |
| **Prompt caching** ([Anthropic](https://platform.claude.com/docs/en/build-with-claude/prompt-caching)) | Stable content first: system prompt, schema, catalog; changing content last. Caching works only with the native Claude API; OpenAI, Gemini and DeepSeek cache automatically |
| **Local observability** | Room stores the prompt (or its hash and references to inputs), response, model, `prompt_version`, `usage`, latency and validation errors. A "recent calls" screen and export for evals |
| **Fallback between models** | On a 60 s timeout, 429, 5xx or a repeated validation error, Opus switches to Sonnet. The schema is shared and the prompt has no vendor-specific features |
| **Cost control** | Provider spending limit, `usage` × price counter in the app, hard `max_tokens` |
| **Safety (health-adjacent)** | The model does not make diagnoses. Injuries and pain are used only as constraints when selecting exercises. For "acute pain", show advice to see a doctor and produce a lighter plan. Local rules (forbidden exercises, load-increase cap) are the last barrier |
| **Streaming and UX** | Show progress and stream the response so that 30–60 s of waiting does not look like a hang; parse the JSON on completion |

## 6. Open questions for R2 (test request)

1. Opus 5.5 through the compat layer with `response_format: json_schema, strict: true` on the actual schema: does it pass without a 400 (unsupported keywords), how long does the first request with grammar compilation take, and how long do subsequent requests take?
2. Real `usage.completion_tokens` (how much reasoning inflates the output) and full latency for Opus 5.5 and Sonnet 5.5 at 15k and 30k input.
3. Can effort be lowered through the compat layer (`extra_body.thinking.enabled` turns into adaptive), or is the native API required?
4. What does a refusal look like in the compat layer: `finish_reason`, response body.
5. Quality on 3–5 golden-set scenarios: Opus 5.5, Sonnet 5.5, GPT-6.2 Sol, Gemini 4 Carbon (manual evaluation and judge).
6. Does Qwen3.8 Max via Zen support strict `json_schema`; how reliable is DeepSeek V4 Pro in `json_object` + validator mode?
7. OpenRouter: is strictness preserved for `anthropic/claude-opus-5-5` and `openai/gpt-6.2-sol` with `require_parameters: true`, and how much latency does the intermediary add?
8. Anthropic rate limits at the initial account tier with 40k input tokens.
9. Is a second adapter for the native `/v1/messages` needed (cache, effort, `refusal`, fallbacks), or is the compat layer sufficient?
