## recruiting-submit 결과 (noticeId 1, 마감 2026-12-14T11:20:11.900739Z)

- 회원 600명 중 요청을 보낸 회원 600명 (마감 전 첫 요청 319, 마감+30s 전 첫 요청 589)
- 제출 요청 768건, 409 비율 58.3%
- k6 판정: 5xx 0건, 마감+유예 전 예상 밖 4xx 355건 (허용 RECRUITING-0301)
- 지연(ms) 전체 n=752 p50=36 p95=98 p99=121 max=362
- 지연(ms) 201 n=304 p50=54 p95=115 p99=131 max=362 / 409 n=448 p50=26 p95=42 p99=58 max=71
- 출발 RPS 최고 18, 평균 10.7 (72초)
- 짧은 타임아웃 뒤 확인 16건: 저장됨 5, 안 됨 11, 확인 실패 0
- 서버(표본 168개): tomcat busy 최대 2, hikari active 최대 5, pending 최대 0, acquire 최대 37.0ms·평균 0.40ms

### 상태별

| 구분 | 건수 |
|---|---|
| 201 | 304 |
| 0 (client 1050) | 16 |
| 409 RECRUITING-0301 | 77 |
| 409 RECRUITING-0332 | 371 |

### 마감 기준 구간별 (before-deadline / grace = 마감~마감+유예 / late)

| 구분 | 건수 |
|---|---|
| before-deadline 0 (client 1050) | 15 |
| before-deadline 201 | 304 |
| before-deadline 409 RECRUITING-0301 | 77 |
| grace 0 (client 1050) | 1 |
| grace 409 RECRUITING-0332 | 355 |
| late 409 RECRUITING-0332 | 16 |

### 클릭 순서별 (click1 = 첫 요청, click2·3 = 겹쳐 누른 요청)

| 구분 | 건수 |
|---|---|
| click1 0 (client 1050) | 16 |
| click1 201 | 302 |
| click1 409 RECRUITING-0301 | 2 |
| click1 409 RECRUITING-0332 | 280 |
| click2 201 | 2 |
| click2 409 RECRUITING-0301 | 53 |
| click2 409 RECRUITING-0332 | 58 |
| click3 409 RECRUITING-0301 | 22 |
| click3 409 RECRUITING-0332 | 33 |
