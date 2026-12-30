# Controlled load testing

**No load test runs before stage 3.**

Load tests run on the maintainer's main computer. **Protecting that computer comes before any result.**

## Hard limits

| Resource | Limit | How it is enforced |
|---|---|---|
| CPU | 8 of 16 threads in total | All containers are pinned to the same 8 threads with `cpuset` |
| System under test | 6 of those 8 threads | `cpuset: "0-5"` |
| Load generator | 2 of those 8 threads | `cpuset: "6-7"`, so it does not steal CPU from the system |
| Memory | 12 GB in total | `mem_limit` in every container, without swap |
| Users | 500 simultaneous | Maximum in the script, not a parameter |
| Duration | 10 minutes per run, ramps included | Timeout in the runner |
| Disk | 5 GB for data and results | Checked before starting; volumes deleted afterwards |

Changing a limit requires the maintainer's approval in a PR.

## Load steps

| Step | Simultaneous users | Purpose |
|---|---|---|
| 1 | 50 | Check that the script and the system work |
| 2 | 200 | Reference step for the performance targets |
| 3 | 500 | Look for the first bottleneck |

A step runs only if the previous one passed. Wait at least 2 minutes between runs so the computer cools down.

## Automatic stop

The runner checks the computer every 5 seconds. It stops the load and then the containers if:

- free memory drops below 4 GB;
- total CPU stays above 80% for 30 seconds;
- errors exceed 20% for 30 seconds, not counting expected rejections;
- the maximum duration is reached;
- the maintainer presses `Ctrl+C`.

With containers limited to half of the threads, CPU above 80% means that the computer is busy with something else.

## Rules

- **Never automatic:** not in CI, not on a schedule and not started by an AI agent.
- The runner shows the step, the limits and the free resources, then asks for confirmation.
- It refuses to start with less than 14 GB of free memory or while another run is active.
- Only our own local environment is a valid target. The address is fixed in the script.
- No tests without a limit, no search for the breaking point and no runs of several hours.

## Thousands of buyers without thousands of connections

The queue is tested with synthetic data: thousands of `QueueEntry` rows that wait without a connection, plus at most 500 live users. This tests the draw, the order and the pace of admission.

It **does not** prove that the system handles thousands of open connections. Published results state both numbers separately: *N synthetic entries, M live users*.

## Memory budget

Estimate for stage 3, to be corrected with real measurements. The one of Kafka is the limit that it already has: [at rest it uses less than half](../../infra/README.md#how-it-is-built).

| Component | GB |
|---|---|
| PostgreSQL | 1.25 |
| Kafka | 1.00 |
| Keycloak | 0.90 |
| Booking and Catalog | 1.00 |
| Payments | 0.50 |
| Ticketing, 2 replicas | 0.90 |
| Waiting Room, 2 replicas | 0.90 |
| Provider simulator | 0.30 |
| Valkey, Nginx and Toxiproxy | 0.35 |
| Observability | 1.25 |
| Load generator | 1.00 |
| **Total** | **9.35** |

Docker Desktop on Windows gives its virtual machine half of the memory by default, which is enough here. No global setting of the computer is changed.

## Results

Each run stores the commit, date, step, limits, CPU and memory of the computer, software versions, results and the invariant check. A run stopped by a limit is reported as stopped, never as passed.

Run each measurement at least three times and publish the median and the range.
