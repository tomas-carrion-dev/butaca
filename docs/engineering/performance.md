# Performance guide

Read when a change affects a hot path, a query, a pool, a cache or the size of the frontend.

## Method

1. Write down the question and the target.
2. Measure the current version.
3. Find the bottleneck with a trace, a profile or `EXPLAIN (ANALYZE, BUFFERS)`.
4. Change one thing.
5. Measure again under the same conditions.
6. Keep the change only if the gain justifies the complexity.

## Initial targets

**These are targets, not results.** Stage 3 confirms or corrects them, with the first load tests. Only the sizes of the bundles, in the last two rows, are checked since stage 1. Published numbers always state the hardware.

| Path | Target | Condition |
|---|---|---|
| Public reads | p95 under 200 ms | Load step 2 of [`load-testing.md`](../planning/load-testing.md) |
| Create a hold | p95 under 300 ms | Load step 2 |
| Accept an order | p95 under 300 ms | Load step 2; the payment runs asynchronously |
| Largest Contentful Paint | 2.5 s or less | Mid-range phone |
| Interaction to Next Paint | 200 ms or less | Mid-range phone |
| Cumulative Layout Shift | 0.1 or less | All pages |
| Initial JavaScript and CSS | Warning at 410 kB, error at 500 kB | Uncompressed, as Angular measures it. Enforced by the build. It was 400 kB until the seat map: `@defer` adds about 8 kB to the initial bundle, which has 399.73 kB with it. The rest is Angular and the login |
| Lazy route | Under 150 kB | Uncompressed. Checked in the review with the build output |

## Hot paths

| Path | Main risk | First measure |
|---|---|---|
| General admission counter | One row updated by everyone | Very short transaction, no remote calls |
| Seat hold | Lock waits and deadlocks | Ordered locks and `SKIP LOCKED` |
| Availability | Many reads of the same data | Compact response, then a short cache if measured |
| Order status | Polling | Poll with backoff; compare with SSE in stage 3 |
| Queue position | Many open connections | SSE with virtual threads, one shared update per batch |

If the general admission counter limits throughput, consider splitting it into buckets. Do it only with a measurement and an ADR: it complicates the capacity invariant.

## Database

- Pool size is a limit, not a goal. Start small, around twice the cores available to PostgreSQL, and adjust by measuring.
- Set statement and lock timeouts.
- Do not hold a connection while waiting for another system.

## JVM

- Set the container memory limit and size the heap relative to it. Leave room for metaspace and threads.
- Evaluate the ahead-of-time cache of recent JDKs to reduce startup time.
- Do not tune the garbage collector without a profile.

## Review checklist

- [ ] How many queries does this request run? Does it grow with the data?
- [ ] What happens with 100 times more rows?
- [ ] What happens if the dependency takes 10 seconds?
- [ ] Which limit is reached first, and how does it fail?
