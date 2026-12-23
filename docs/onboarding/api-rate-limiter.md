# API Rate Limiter

## 역할

API Rate Limiter는 FE 버그, 재시도 루프, 동일 사용자의 짧은 시간 반복 호출을 애플리케이션 진입 지점에서 빠르게 제한한다.

이 기능은 DDoS 전체 방어를 담당하지 않는다. DispatcherServlet까지 도달한 Spring MVC 요청 중 설정에 포함된 경로를 대상으로, 같은 client와 같은 endpoint pattern의 요청이 설정된 한도를 넘으면 `429 Too Many Requests`를 반환한다.

## 적용 위치

Rate Limiter는 `HandlerInterceptor`로 동작한다.

- 등록 위치: `monolith/src/main/java/com/umc/product/global/config/WebMvcConfig.java`
- 구현 위치: `monolith/src/main/java/com/umc/product/global/ratelimit`
- 설정 prefix: `app.api-rate-limit`
- 기본 활성화: `API_RATE_LIMIT_ENABLED`가 없으면 활성화된다.
- 비활성화: `API_RATE_LIMIT_ENABLED=false`
- 테스트 프로필: `application-test.yml`에서 끈다. 요청 제한을 검증하는 통합 테스트는 `app.api-rate-limit.enabled=true`로 켠다.

MVC 인터셉터 실행 순서는 `global/config/InterceptorOrder`의 값으로 정한다. Spring은 어느 configurer에서 몇 번째로 등록했는지와 관계없이 이 값으로 정렬한다.

1. `TraceIdHeaderInterceptor` (`TRACE_ID_HEADER`): MDC의 `traceId`를 `X-Trace-Id` 응답 헤더로 붙인다.
2. 모든 MVC rate limiter (`RATE_LIMIT`): `ApiRateLimitInterceptor`, `DemodayGuestRateLimitInterceptor`.
3. `LoggingInterceptor` (`LOGGING`).

차단된 요청은 `LoggingInterceptor`에 닿지 않으므로 `api_request_started`·`api_request_completed` 로그와 client 요청 metric을 남기지 않는다. `X-Trace-Id` 헤더는 limiter보다 먼저 붙으므로 429 응답에도 남는다. 새 rate limiter를 등록할 때는 `.order(InterceptorOrder.RATE_LIMIT)`를 붙인다. `.order()`를 빠뜨려도 Spring 기본값 0이 `RATE_LIMIT`과 같아서 trace id 뒤, 로깅 앞에서 실행된다. 같은 값을 가진 인터셉터끼리는 등록 순서를 따른다. configurer는 패키지 이름 순으로 등록되므로 `DemodayGuestRateLimitInterceptor`가 `ApiRateLimitInterceptor`보다 먼저 돈다.

차단량은 아래 관측 절의 metric과 key별 차단 로그로 본다.

```mermaid
flowchart TB
    Client["Client"]
    Dispatcher["DispatcherServlet"]
    TraceId["TraceIdHeaderInterceptor"]
    Logging["LoggingInterceptor"]
    RateLimit["ApiRateLimitInterceptor"]
    Controller["Controller"]
    ErrorWriter["ApiErrorResponseWriter"]

    Client --> Dispatcher
    Dispatcher --> TraceId
    TraceId --> RateLimit
    RateLimit -->|"allowed"| Logging
    Logging --> Controller
    RateLimit -->|"blocked"| ErrorWriter
    ErrorWriter -->|"429 COMMON-429"| Client
```

## 요청 처리 흐름

`ApiRateLimitInterceptor`는 요청마다 다음 순서로 동작한다.

1. `RateLimitRouteResolver`가 Spring MVC route pattern을 구한다.
2. `RateLimitClientKeyResolver`가 인증 사용자 또는 익명 IP 기준 client key를 만든다.
3. `RateLimitPolicyResolver`가 설정을 기준으로 적용할 정책을 고른다.
4. `RateLimitBucketRegistry`가 bucket key에 해당하는 Bucket4j bucket을 Caffeine에서 가져오거나 새로 만든다.
5. Bucket에서 token 1개를 소비한다.
6. token 소비에 성공하면 요청을 controller로 보낸다.
7. token 소비에 실패하면 `429` 응답을 작성하고 controller는 실행하지 않는다.

```mermaid
sequenceDiagram
    participant Client as Client
    participant Interceptor as ApiRateLimitInterceptor
    participant Route as RateLimitRouteResolver
    participant Key as RateLimitClientKeyResolver
    participant Policy as RateLimitPolicyResolver
    participant Registry as RateLimitBucketRegistry
    participant Bucket as Bucket4j Bucket
    participant Controller as Controller
    participant Error as ApiErrorResponseWriter
    participant Metrics as ApiRateLimitMetrics

    Client->>Interceptor: HTTP request
    Interceptor->>Route: resolve(request)
    Route-->>Interceptor: routePattern
    Interceptor->>Key: resolve(request)
    Key-->>Interceptor: clientKey
    Interceptor->>Policy: resolve(method, routePattern, requestUri, authenticated)
    Policy-->>Interceptor: RateLimitPolicy or empty

    alt "policy is empty"
        Interceptor->>Controller: pass
    else "policy exists"
        Interceptor->>Registry: get(bucketKey, policy)
        Registry-->>Interceptor: Bucket
        Interceptor->>Bucket: tryConsumeAndReturnRemaining(1)
        alt "token consumed"
            Interceptor->>Metrics: record allowed
            Interceptor->>Controller: pass
        else "token rejected"
            Interceptor->>Metrics: record blocked
            Interceptor->>Error: write COMMON-429
            Error-->>Client: 429 Too Many Requests
        end
    end
```

## Bucket key

Bucket key는 다음 형식이다.

```text
{clientKey}:{HTTP method}:{routePattern}
```

예시는 다음과 같다.

```text
member:42:GET:/api/v1/projects/{projectId}
guest:73:GET:/api/v1/demoday/polls/{pollId}/participations/me
ip:203.0.113.7:POST:/api/v1/projects/{projectId}/applications
```

`memberId` 또는 IP만으로 제한하지 않고 method와 route pattern까지 포함한다. 같은 사용자가 서로 다른 API를 호출하는 경우 bucket이 분리되고, 같은 API의 path variable 값만 달라지는 경우에는 같은 bucket을 공유한다.

## Route pattern 결정

`RateLimitRouteResolver`는 Spring MVC가 제공하는 `HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE`를 우선 사용한다.

```text
/api/v1/projects/1       -> /api/v1/projects/{projectId}
/api/v1/projects/999     -> /api/v1/projects/{projectId}
```

매핑되는 route pattern이 없으면 raw URI를 사용하지 않고 `unmapped` 고정값을 사용한다. 이렇게 해야 임의 경로 스캔이 매 요청마다 새로운 bucket을 만들거나 metric tag cardinality를 늘리는 문제를 막을 수 있다.

다만 적용 범위 판단은 request URI를 같이 본다. 예를 들어 `/api/**`에 포함되는 미매핑 요청은 `unmapped` bucket으로 제한하고, `/docs/**`처럼 제외 경로에 속한 미매핑 요청은 제한하지 않는다.

```mermaid
flowchart TD
    Start["Resolve route pattern"]
    HasPattern{"BEST_MATCHING_PATTERN_ATTRIBUTE exists?"}
    Pattern["Use Spring MVC route pattern"]
    Unmapped["Use fixed routePattern: unmapped"]
    Policy{"Included and not excluded?"}
    Limited["Rate limit applies"]
    Pass["Pass without rate limit"]

    Start --> HasPattern
    HasPattern -->|"yes"| Pattern
    HasPattern -->|"no"| Unmapped
    Pattern --> Policy
    Unmapped --> Policy
    Policy -->|"yes"| Limited
    Policy -->|"no"| Pass
```

## Client key 결정

`RateLimitClientKeyResolver`는 인증 principal 종류에 따라 회원 또는 데모데이 게스트 식별자를 사용한다.

```text
member:{memberId}
guest:{entryCodeId}
```

따라서 공용 Wi-Fi나 NAT 환경에서도 인증된 데모데이 게스트는 같은 IP의 다른 게스트와 bucket을 공유하지 않는다.
반대로 같은 공인 IP를 쓰는 비로그인 사용자(행사장 Wi-Fi, NAT)는 아래 `ip:{remoteAddr}` bucket 하나를 나눠 쓴다.
게스트 입장 코드 제출은 인증 전 요청이므로 이 전역 정책에서 제외하고, 별도의 IP 기반
`DemodayGuestRateLimitInterceptor`와 `demoday.guest-rate-limit` 설정으로 제한한다.

지원하는 인증 principal이 없으면 `request.getRemoteAddr()` 값을 사용한다.

```text
ip:{remoteAddr}
```

애플리케이션 코드는 프록시 헤더를 직접 파싱하지 않는다. `server.forward-headers-strategy=native`로 Tomcat `RemoteIpValve`가
요청을 정리하고, rate limiter와 감사 로그, 지원서 제출 IP, 요청 로그 `clientIp`는 모두 그 결과인 `remoteAddr`를 쓴다.

- `RemoteIpValve`는 바로 앞 요청자가 내부 프록시일 때만 다음 네 헤더를 반영한다: `X-Forwarded-For`, `X-Forwarded-Proto`,
  `X-Forwarded-Host`, `X-Forwarded-Port`. 내부 프록시 기준은 Spring Boot `server.tomcat.remoteip.internal-proxies` 기본값이며,
  K3s Pod 대역(`10.42.0.0/16`)의 Traefik이 여기에 든다.
- 운영 Traefik은 클라이언트가 보낸 `X-Forwarded-*` 값을 지우고 실제 접속 IP로 다시 채운다(umc-product-infra
  `ansible/roles/k3s/templates/traefik-config.yaml.j2`의 `forwardedHeaders`). 그래서 `X-Forwarded-For`에는 값이 하나만 온다.
- 요청 주소가 필요하면 `HttpServletRequest`의 scheme, host, port를 쓴다. 요청 헤더를 읽어 클라이언트 IP나 절대 URL을 직접 만들지 않는다.

## 정책 선택

기본 설정은 다음과 같다.

| 대상 | 초당 제한 | 분당 제한 |
|---|---:|---:|
| 인증 사용자(회원·데모데이 게스트) | 20 req/s | 300 req/min |
| 익명 IP | 5 req/s | 60 req/min |

현재 기본 설정에는 endpoint별 route override가 없다. 실제 서비스에 비싼 API가 생기면 `app.api-rate-limit.route-policies`에 명시적으로 추가한다.

정책 선택 조건은 다음 순서다.

1. `enabled=false`면 제한하지 않는다.
2. `OPTIONS` 요청은 제한하지 않는다.
3. include path에 없으면 제한하지 않는다.
4. exclude path에 있으면 제한하지 않는다.
5. 명시된 `route-policies`와 method/path가 맞으면 해당 정책을 사용한다.
6. 위 조건에 걸리지 않으면 인증 여부에 따라 default 정책을 사용한다.

```mermaid
flowchart TD
    Request["Request"]
    Enabled{"enabled?"}
    Options{"OPTIONS?"}
    Included{"include path?"}
    Excluded{"exclude path?"}
    Override{"route policy matched?"}
    RoutePolicy["Use route policy"]
    Auth{"authenticated?"}
    AuthDefault["Use authenticated-default"]
    AnonDefault["Use anonymous-default"]
    NoLimit["No rate limit"]

    Request --> Enabled
    Enabled -->|"no"| NoLimit
    Enabled -->|"yes"| Options
    Options -->|"yes"| NoLimit
    Options -->|"no"| Included
    Included -->|"no"| NoLimit
    Included -->|"yes"| Excluded
    Excluded -->|"yes"| NoLimit
    Excluded -->|"no"| Override
    Override -->|"yes"| RoutePolicy
    Override -->|"no"| Auth
    Auth -->|"yes"| AuthDefault
    Auth -->|"no"| AnonDefault
```

## Bucket 저장 방식

`RateLimitBucketRegistry`는 Caffeine cache에 Bucket4j `Bucket`을 저장한다.

- 기본 maximum size: `100000`
- 기본 expire after access: `PT10M`
- bucket당 limit: 초 단위 limit과 분 단위 limit을 함께 가진다.
- refill 방식: `refillGreedy`

초 단위 limit은 순간 폭주를 막고, 분 단위 limit은 짧은 burst가 반복되는 상황을 완화한다.

## 제한 초과 응답

token 소비에 실패하면 controller는 실행되지 않고 `ApiErrorResponseWriter`가 기존 공통 에러 응답 형식으로 `COMMON-429`를 작성한다.

응답 헤더는 다음 값을 포함한다.

| Header | 의미 |
|---|---|
| `Retry-After` | 다시 시도하기까지 기다릴 초 단위 시간 |
| `X-RateLimit-Limit` | 적용된 초당 제한값 |
| `X-RateLimit-Remaining` | 남은 token 수. 차단 시 `0` |

응답 예시는 다음과 같다.

```http
HTTP/1.1 429 Too Many Requests
Retry-After: 1
X-RateLimit-Limit: 20
X-RateLimit-Remaining: 0
```

```json
{
  "success": false,
  "code": "COMMON-429",
  "message": "요청이 너무 많습니다. 잠시 후 다시 시도해주세요."
}
```

## 관측

`ApiRateLimitMetrics`는 다음 counter를 기록한다.

```text
api.rate_limit.requests.total
```

tag는 다음과 같다.

| Tag | 예시 |
|---|---|
| `result` | `allowed`, `blocked` |
| `rule` | `authenticated-default`, `anonymous-default`, `custom` |
| `method` | `GET`, `POST` |
| `uriTemplate` | `/api/v1/projects/{projectId}`, `unmapped` |
| `clientType` | `WEB`, `GUEST`, `ANONYMOUS`, `UNKNOWN` |

metric tag에는 raw `memberId`, `entryCodeId`, IP를 넣지 않는다. 차단 로그도 `rule`, `method`, `routePattern`, `clientType`, `retryAfterSeconds`, `keyHash`, `suppressedSinceLastLog`만 남긴다.

차단 로그 `api_rate_limit_blocked`는 bucket key마다 1분에 한 줄만 남긴다. 그 1분 안의 나머지 차단은 개수만 세고, 다음 구간 첫 줄의 `suppressedSinceLastLog`에 담는다. 같은 `keyHash`가 매분 찍히고 `suppressedSinceLastLog`가 크면 그 key가 계속 한도를 넘고 있다는 뜻이다. 정확한 차단 총량은 `result=blocked` counter로 본다.

`RateLimitBlockLogSampler`는 key별 구간을 Caffeine cache에 둔다. 항목 수 상한과 만료는 bucket cache와 같은 `API_RATE_LIMIT_CACHE_MAXIMUM_SIZE`, `API_RATE_LIMIT_CACHE_EXPIRE_AFTER_ACCESS` 값을 쓴다. sampler가 bucket cache보다 작으면 bucket이 남은 key의 구간만 먼저 밀려나 차단마다 로그가 다시 남기 때문이다. 만료되거나 밀려난 key에 남아 있던 생략 개수는 로그에 남지 않고 counter에만 남는다.

## 운영 시 주의사항

- 이 rate limiter는 애플리케이션 인스턴스 내부 메모리 기반이다. 여러 pod가 있으면 pod마다 bucket이 따로 생긴다.
- 전체 서비스 공통 한도를 강하게 보장해야 하면 Redis 기반 distributed limiter나 Gateway/CDN rate limit을 별도 레이어로 둔다.
- Spring Security 앞단에서 차단되는 토큰 없는 보호 API flood는 이 interceptor까지 도달하지 않을 수 있다.
- GraphQL처럼 단일 endpoint로 여러 operation이 들어오는 구조는 `method + routePattern`만으로 충분하지 않다. GraphQL 도입 시 operation name 또는 persisted query id 기준의 별도 정책이 필요하다.
- 없는 API에 대한 route policy는 기본값에 넣지 않는다. 실제 비싼 endpoint가 생길 때 `app.api-rate-limit.route-policies`에 명시한다.
