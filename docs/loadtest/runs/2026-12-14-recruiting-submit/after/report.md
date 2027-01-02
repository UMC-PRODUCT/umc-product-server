## recruiting-submit 결과 (noticeId 1, 마감 2026-12-14T11:32:40.181036Z)

- 회원 600명 중 요청을 보낸 회원 600명 (마감 전 첫 요청 320, 마감+30s 전 첫 요청 590)
- 제출 요청 768건, 409 비율 23.2%
- k6 판정: 5xx 0건, 마감+유예 전 예상 밖 4xx 0건 (허용 RECRUITING-0301,RECRUITING-0334)
- 지연(ms) 전체 n=743 p50=49 p95=110 p99=136 max=312
- 지연(ms) 201 n=565 p50=60 p95=114 p99=144 max=312 / 409 n=178 p50=20 p95=38 p99=60 max=63
- 출발 RPS 최고 17, 평균 10.7 (72초)
- 짧은 타임아웃 뒤 확인 25건: 저장됨 8, 안 됨 17, 확인 실패 0
- 서버(표본 167개): tomcat busy 최대 2, hikari active 최대 4, pending 최대 0, acquire 최대 24.0ms·평균 0.38ms

### 상태별

| 구분 | 건수 |
|---|---|
| 201 | 565 |
| 0 (client 1050) | 25 |
| 409 RECRUITING-0301 | 149 |
| 409 RECRUITING-0332 | 15 |
| 409 RECRUITING-0334 | 14 |

### 마감 기준 구간별 (before-deadline / grace = 마감~마감+유예 / late)

| 구분 | 건수 |
|---|---|
| before-deadline 0 (client 1050) | 13 |
| before-deadline 201 | 307 |
| before-deadline 409 RECRUITING-0301 | 71 |
| before-deadline 409 RECRUITING-0334 | 6 |
| grace 0 (client 1050) | 12 |
| grace 201 | 258 |
| grace 409 RECRUITING-0301 | 78 |
| grace 409 RECRUITING-0334 | 8 |
| late 409 RECRUITING-0332 | 15 |

### 클릭 순서별 (click1 = 첫 요청, click2·3 = 겹쳐 누른 요청)

| 구분 | 건수 |
|---|---|
| click1 0 (client 1050) | 25 |
| click1 201 | 562 |
| click1 409 RECRUITING-0332 | 10 |
| click1 409 RECRUITING-0334 | 3 |
| click2 201 | 3 |
| click2 409 RECRUITING-0301 | 96 |
| click2 409 RECRUITING-0332 | 3 |
| click2 409 RECRUITING-0334 | 11 |
| click3 409 RECRUITING-0301 | 53 |
| click3 409 RECRUITING-0332 | 2 |
