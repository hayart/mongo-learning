# mongo-learning

One small Spring Boot service for learning MongoDB, modeled on how `fxconnect` uses it in `fx-settings`
(and a little of `fx-polygon`). It is intentionally simple: 2 business collections + an outbox.

## What is MongoDB, in 5 lines

- A **document database**: you store JSON-like records (documents) in **collections** (like tables).
- Documents in one collection can have different fields; nested data and lists are normal.
- Every document has an `_id` (here an `ObjectId`, shown as a String in Java).
- You find documents with a **query** (`{status: 2, segment: "RETAIL"}`); **indexes** make queries fast.
- A **replica set** is a group of copies of the data. It is required for **transactions**.

## Map to fxconnect

| Here | In fxconnect (`fx-settings`) | Idea |
|---|---|---|
| `SpreadHeader`, `SpreadDetail` | `SpreadMatrixHeader`, `SpreadMatrixDetail` | two collections linked by `headerId` |
| `@CompoundIndex` on the header | `idx_active_target_lookup` | index that matches a common query |
| enum stored as int (`MongoConfig`) | `MongoConfiguration` converters | custom converters |
| `@Version` | `@Version` on the header | optimistic locking |
| `@EnableMongoAuditing` | same | `createdAt` / `updatedAt` |
| `SpreadSearchService` | `SpreadMatrixHeaderService.findAll` | dynamic `Query` with `MongoTemplate` |
| `OutboxService` + `OutboxPoller` | `OutboxEnqueueService` + `OutboxPollerService` | outbox pattern with retries |
| `ExpiryScheduler` + ShedLock | `SpreadMatrixScheduler` | one instance runs a job, lock kept in Mongo |
| `@Transactional` around header + outbox | **not done** in fx-settings | the two writes are separate there |
| `SchedulerLock` on the poller | **not present** in fx-settings | avoids duplicate sends with 2 instances |

## Run it

```bash
docker compose up -d            # MongoDB 7 (single-node replica set) + Mongo Express
mvn -DskipTests package
java -jar target/mongo-learning-0.1.0.jar     # http://localhost:8083
```

Settings live in `.env` (copy `.env.example`; git-ignored).

`docker compose up -d` starts **two containers, but only one is a database**:

| Container | What it is | Port |
|---|---|---|
| `learn-mongo` | the real MongoDB | 27020 |
| `learn-mongo-express` | web client to look at the data (not a database) | 8084 (no login: local use only) |

The `learn` database does not exist until the app writes to it for the first time. The container has no named
volume, so if you recreate it (`docker compose down`, then `up`) the data starts empty again.

## How to test

Send data over REST, look at what MongoDB stored, then read it back over REST.

**1. Start the app** from the project folder:

```bash
cd ~/Documents/projects/mongo-learning
java -jar target/mongo-learning-0.1.0.jar
```

**2. Send data** from a second terminal:

```bash
curl -X POST localhost:8083/headers -H 'Content-Type: application/json' -d '{"name":"VIP EUR","segment":"VIP","product":"CASH","effectiveTo":"2030-01-01T00:00:00","details":[{"currencyPair":"EUR/AMD","direction":"BUY","spreadValue":0.75}]}'
```

The answer contains an `id`: use it as `<id>` below. Expected: `"status":"DRAFT"`.

**3. Look at it:** open <http://localhost:8084>. The database `learn` should now be listed, with `spread_header`
and `spread_detail`. Open a document and check that `status` is `1` and `spreadValue` is a Decimal128.

**4. Activate it**, using the `id` from step 2:

```bash
curl -X POST localhost:8083/headers/<id>/activate
```

Refresh `outbox_events` in the client. You'll see 2 rows that become `SENT` after a few seconds
(the poller runs every 5 seconds).

**5. Read it back** and compare with what you saw:

```bash
curl 'localhost:8083/headers?segment=VIP'
curl localhost:8083/headers/<id>/details
curl localhost:8083/outbox
```

If the `learn` database still doesn't appear after step 2, check that the app started without errors: if it
did not start, it did not write.

**Optional**

- Run a query by hand: in Mongo Express open `spread_header` and search with `{ "segment": "VIP" }`.
- Activate the same header again: the answer is `409` ("Only a DRAFT can be activated").
- Two instances and the lock: start a second copy with `java -jar target/mongo-learning-0.1.0.jar --server.port=8085`
  and watch which one logs `closeExpired` at the start of each minute and which one logs `SEND to`.
  Check `db.shedLock.find()` in mongosh. (`lockedBy` is the host name, so on one machine both instances show the
  same value: tell them apart by their logs.)

## Look inside the database (mongosh)

```bash
docker exec -it learn-mongo mongosh learn
```

```js
show collections                                   // spread_header, spread_detail, outbox_events, shedLock
db.spread_header.findOne()                         // status is 2, not "ACTIVE"; _class is added by Spring
db.spread_detail.findOne()                         // spreadValue is Decimal128, direction is 1
db.spread_header.getIndexes()                      // idx_status_segment_product, effectiveTo, _id_
db.spread_header.find({status: 2, segment: "RETAIL"}).explain("queryPlanner").queryPlanner.winningPlan
db.outbox_events.find({}, {type: 1, status: 1, retryCount: 1})
db.shedLock.find()                                 // locks taken by the scheduled jobs
```

## Tests (`mvn test`, needs Docker)

Testcontainers starts a throw-away MongoDB replica set and removes it after the tests.

| Test | What it teaches |
|---|---|
| `MongoBasicsTest` **(start here)** | `_id` as ObjectId, enum as int code, `BigDecimal` as Decimal128, indexes created from annotations, `@Version` conflict, auditing |
| `SpreadQueryTest` | derived queries (method name = query), dynamic filters with `MongoTemplate`, paging |
| `ActivationTransactionTest` | outbox rows written with the header; a failure rolls **both** back (transaction) |
| `OutboxPollerTest` | send, retry with backoff `2^n * 5s`, `FAILED` after max retries, recovery |
| `SchedulerLockTest` | expired headers closed; the second instance cannot take a held lock |

Each test has a comment with the matching `mongosh` command or fxconnect class.

## Good to know

- **Spring Data does not create indexes by default.** `auto-index-creation: true` is needed (fx-settings sets it too).
- **`BigDecimal` is stored as a String unless you configure it.** `MongoConfig` switches it to Decimal128, so
  numbers can be compared and sorted in the database.
- **Transactions need a replica set** and are not auto-configured: see `MongoTransactionManager` in `MongoConfig`.
- **The outbox does not make delivery exactly-once.** A message can be sent and the app can crash before it marks
  the row `SENT`, so receivers must tolerate duplicates.

## Exercises

1. In mongosh, run `db.spread_header.find({segment: "RETAIL"}).explain("executionStats")` and compare it with the
   query that includes `status` first. Which one uses `idx_status_segment_product`?
2. Remove `@Transactional` from `SpreadService.activate`, then run `failureRollsEverythingBack`. What breaks?
3. Add `@Indexed(unique = true)` on a new `code` field (like `BranchGroup.groupCode`) and try to insert a duplicate.
4. Add an aggregation: number of ACTIVE headers per segment (`MongoTemplate.aggregate`).
5. Replace `LoggingMessageSender` with a RabbitMQ sender, as `fx-settings` does.
