# 9. Data and distributed systems

[Project](../README.md) | [Overview](README.md)

| Topic | Gist | Read |
|---|---|---|
| Data models | Relational, document and graph models fit different access patterns | DDIA ch. 3 |
| Storage engines | B-trees favor reads, LSM trees favor writes | DDIA ch. 4 |
| Replication | Copies increase availability and create lag | DDIA ch. 6 |
| Sharding | Splits data by key. Hot keys are the main risk | DDIA ch. 7 |
| Transactions | Isolation levels differ. Know which anomalies yours allows | DDIA ch. 8 |
| Partial failure | Networks, clocks and pauses are unreliable | DDIA ch. 9 |
| Consistency | Linearizability and consensus are possible, but cost availability and latency | DDIA ch. 10 |
| Batch and streams | Derive data from an immutable log of events | DDIA ch. 11-13 |
| Data ownership | Each piece of data has exactly one owning service | HardParts ch. 9 |
| Distributed reads | Call, replicate or cache. Each has a price | HardParts ch. 10 |

**See:** several participants with one result in [21.11](21-architecture-and-resource-patterns.md#2111-several-participants-one-result) | old values that return to the cache in [23.8](23-workflows-and-events.md#238-cache-aside-and-the-late-write) | sagas and events in [23](23-workflows-and-events.md)

**Remember:** A timeout does not tell you whether the operation was executed.

---

[Project](../README.md) | [Overview](README.md)
