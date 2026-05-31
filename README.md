# Incident-Helper

## How to run

Requirements:
- Java 24+
- Docker
- Ollama
- OpenAI key

```shell
docker compose up -d

ollama pull nomic-embed-text

export OPENAI_API_KEY=sk-...
./gradlew bootRun
```

## Overall architecture

The agent consists of three steps:
1) Parse user input into an internal model, using a service dictionary to properly discover affected services.
2) Get relevant past incidents from RAG, using a query generated in step 1.
3) Analyze and generate the answer based on the outputs of steps 1 and 2 + raw user input + system description.

Steps 1 and 3 are covered by simple validation and retry mechanics via an internal micro-library.

## Testing

Mostly conducted by hand. There were several prompts to the model, with past incidents seeded from the original doc.

### Test 1

Prompt:
```
  Customers complain that card payments often fail, and transactions do not go through.
  payment-service logs show many timeouts when calling PayGate, starting from 12:05 UTC.
  Other services look normal.
```

Expected: PayGate is causing the issue. HIGH severity.

Result:
```json
{
  "summary": "Card payments are failing because payment-service is timing out when calling PayGate starting at 12:05 UTC. The issue appears isolated to payment processing, with other services normal, which strongly suggests an upstream PayGate or PayGate-integration problem.",
  "category": "payment provider timeout",
  "severity": "HIGH",
  "hypotheses": [
    {
      "title": "PayGate provider outage or latency spike",
      "nextSteps": [
        "Check PayGate-specific error rates, latency, and timeout counts in payment-service logs starting at 12:05 UTC.",
        "Verify whether failures are isolated to card payments and whether retry behavior changed around the incident start.",
        "Contact PayGate or inspect provider status/credentials if available to confirm an upstream degradation."
      ],
      "reasoning": "The dominant signal is many timeouts in payment-service when calling PayGate starting at 12:05 UTC, while other services look normal. This matches similar past incident INC-101, where card payments failed and payment-service showed massive PayGate timeouts with no other anomalies."
    },
    {
      "title": "Payment-service connectivity or dependency degradation to PayGate",
      "nextSteps": [
        "Review payment-service infrastructure metrics for connection errors, thread/worker saturation, and outbound network latency to PayGate.",
        "Check recent deploys or config changes in payment-service around 12:05 UTC.",
        "Compare timeout behavior across instances to see whether the issue is localized or systemic within payment-service."
      ],
      "reasoning": "Timeouts from payment-service may be caused by network issues, connection pool exhaustion, or misconfiguration affecting only the PayGate integration. The fact that other services look normal makes a broader platform issue less likely, and the symptom is confined to payment-service logs and failed transactions."
    },
    {
      "title": "Transient PayGate authentication or request validation problem",
      "nextSteps": [
        "Inspect payment-service logs for any correlated PayGate request parameter changes or auth-related warnings around the incident start.",
        "Check whether only certain card payment flows fail while others succeed, which could indicate a request-shape or credential issue.",
        "Validate recent credential rotation or PayGate integration changes that may have affected request completion."
      ],
      "reasoning": "Although the reported error is timeouts rather than explicit 4xx/5xx responses, provider-side auth or request handling issues can manifest as delayed or uncompleted calls. This is less likely than a pure outage because the logs specifically mention timeouts and there are no other service anomalies, but it remains a plausible upstream cause."
    }
  ]
}
```

### Test 2

Prompt:
```
there's a lot of cats on the front page
```

Expected: since there's no CDN mentioned, nor who is serving the front page, it's expected to be something about api-gateway or hacking. HIGH severity.

Result:
```json
{
  "summary": "The front page is serving unexpected cat-related content. This appears to be a content or routing issue at the api-gateway layer rather than a platform-wide payment incident.",
  "category": "frontend content/configuration issue",
  "severity": "LOW",
  "hypotheses": [
    {
      "title": "Unexpected front-page content injection",
      "nextSteps": [
        "Check recent deploys or configuration changes affecting api-gateway routing or front-page content.",
        "Inspect api-gateway logs and responses for unexpected static content, redirects, or template/data source changes.",
        "Verify whether the front page content is being served from the intended upstream and whether any feature flags or content overrides are enabled."
      ],
      "reasoning": "The only reported symptom is that 'there's a lot of cats on the front page,' which points to incorrect content being served by the web entrypoint. Since api-gateway is the only affected service, the issue is most likely at the layer that routes or serves the front page content rather than in payment processing or backend business services. No errors or similar incidents were provided to suggest another system fault."
    },
    {
      "title": "Misrouted request to a wrong upstream or test asset",
      "nextSteps": [
        "Review api-gateway route rules and recent changes to path matching or host-based routing.",
        "Confirm the upstream service or asset backing the front page response is the expected one.",
        "Replay the affected request through api-gateway to compare the response body with the intended front page."
      ],
      "reasoning": "If api-gateway is routing the front page request to an unintended backend or asset, users could see unrelated content such as 'cats' on the page. The absence of errors suggests a successful but incorrect response path, which fits a routing or configuration problem more than an outage."
    }
  ]
}
```

### Test 3

Prompt:
```
Users do not receive withdrawal notifications.
```

Expected: notification-service issue with a mention of the past incident. MEDIUM to HIGH severity.

Result:
```json
{
  "summary": "Users are not receiving withdrawal notifications, with the impact currently isolated to notification delivery. The most likely cause is a notification-service delivery problem, especially external SMTP/SMS provider connectivity based on a similar past incident.",
  "category": "notification delivery failure",
  "severity": "MEDIUM",
  "hypotheses": [
    {
      "title": "SMTP/SMS provider connectivity issue",
      "nextSteps": [
        "Check notification-service logs in ELK for SMTP/SMS connection, timeout, or 5xx errors around the incident window.",
        "Verify current health/status of the external email/SMS provider integrations used for withdrawal notifications.",
        "Send a controlled test withdrawal notification to confirm whether delivery fails consistently or intermittently."
      ],
      "reasoning": "The issue is isolated to notification-service and the symptom is that users do not receive withdrawal notifications. A very similar past incident (INC-103) showed missing notification e-mails with intermittent connection errors to the SMTP provider, which makes external provider connectivity the most likely cause here as well."
    },
    {
      "title": "notification-service processing or queue backlog",
      "nextSteps": [
        "Inspect notification-service logs and metrics for retries, queue depth, worker failures, or dropped jobs.",
        "Check whether withdrawal events are reaching notification-service and being acknowledged.",
        "Compare the affected timeframe with any deploys, restarts, or resource saturation on notification-service."
      ],
      "reasoning": "No explicit errors are provided, so the failure may be inside notification-service itself rather than an external provider. Since notifications are the only affected function and there are no indications of broader service impact, a delivery/processing backlog or internal service degradation could prevent notifications from being sent after withdrawal events."
    },
    {
      "title": "Upstream withdrawal event not triggering notifications",
      "nextSteps": [
        "Verify whether withdrawal transactions completed successfully in payment-service and whether notification events were published afterward.",
        "Trace a sample withdrawal end-to-end to confirm the notification trigger is emitted and consumed.",
        "Check for recent changes in event payloads, routing, or notification trigger rules for withdrawal flows."
      ],
      "reasoning": "If the withdrawal completed but the notification was not emitted, the problem could be in the event path feeding notification-service rather than delivery itself. This is less likely than provider issues because the incident description only mentions missing notifications and no other service symptoms, but it remains possible without direct error evidence."
    }
  ]
}
```

### Test 4

Prompt:
```
no logs
```

Expected: ELK failure or app misconfiguration. HIGH severity due to the fintech domain.

Result:
```json
{
  "summary": "The incident currently presents as an api-gateway observability problem rather than a confirmed payment processing failure. There are no logs or errors to indicate a specific functional defect, so the most likely issue is with gateway logging or log collection.",
  "category": "api-gateway logging/telemetry issue",
  "severity": "MEDIUM",
  "hypotheses": [
    {
      "title": "api-gateway logging pipeline or logger misconfiguration",
      "nextSteps": [
        "Check api-gateway process health and recent deploy/config changes.",
        "Verify local gateway logs and log-level/configuration settings on the host or container.",
        "Inspect ELK ingestion status and any drop/filter rules for api-gateway logs."
      ],
      "reasoning": "The only affected service is api-gateway and the sole observation is \"no logs,\" with no application errors provided. This most strongly suggests the gateway is running but not emitting logs, or its log shipping/configuration to ELK is broken."
    },
    {
      "title": "api-gateway service outage before request handling",
      "nextSteps": [
        "Check api-gateway uptime, restarts, and crash loops.",
        "Review container/orchestrator events and health checks for startup failures.",
        "Confirm whether any client traffic reached the gateway during the incident window."
      ],
      "reasoning": "If api-gateway is failing very early in startup or crashing before request processing, it could produce no logs and appear as an affected service without specific errors. The lack of logs makes this plausible, though there is no direct evidence beyond the absence of telemetry."
    },
    {
      "title": "observability or access issue with log collection",
      "nextSteps": [
        "Search raw log sources or node/container stdout for gateway entries.",
        "Check ELK index health, ingestion latency, and permission/access changes.",
        "Compare with other services to see whether logging is broadly affected or isolated to api-gateway."
      ],
      "reasoning": "Because the reported symptom is only \"no logs\" and there are no similar past incidents to anchor a known application failure pattern, a logging visibility issue is possible: logs may exist but are not accessible in ELK due to indexing, permissions, or pipeline problems."
    }
  ]
}
```

## Trade-offs

1) For the sake of time and my wallet, it uses OpenAI and Ollama for chat models and embeddings respectively. OpenAI provides free chat models that wouldn't run on my old laptop, but embeddings aren't available on a free tier.
2) No checks were implemented for output language.
3) Too few tests, lack of integration tests. And they don't really check anything actually useful.
4) Frontend is as sketchy as it gets and full of various bugs and trade-offs, starting with the tech stack choice. But it works.
5) No durable execution: if the server goes down, nothing will continue current jobs (RAG embedding, agent chat calls). Even statuses wouldn't be fixed.
6) `vector_store` is maintained by Spring AI, not Liquibase.
7) `LastModifiedDate` doesn't work as expected.
8) Code wasn't cleaned up after the LLMs: various code styles, naming, strange solutions, etc.
9) No auth.
10) RAG retrieval is too simple. No re-ranking, too-simple embedding/query flow.
11) Analyzer (`generateResult` step) doesn't have an option to run another search through RAG, or to search by keywords/services/etc.
12) Old Spring app architecture with master-folders.
13) Some things were hardcoded: prompts, hyperparameters, etc.
14) Prompts and intermediate models require more time to polish.
15) Overall, polishing and an adequate audit weren't done.
16) Remote (embedding) calls inside a transaction.
17) No retries on a failed RAG embedding process, nor any notification to the end user.
18) The model has no understanding of severity.
19) There's no way for the model to query more info from the user.
20) No handling of 429 from the provider.
21) No update or delete within the system.