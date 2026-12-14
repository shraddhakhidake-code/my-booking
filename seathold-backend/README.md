# SeatHold Backend (Spring Boot + MySQL)

## How to Run
1. Ensure MySQL is running on `localhost:3306` with user `root` and password `root` (or configure `src/main/resources/application.properties`).
2. Start the backend:
   ```bash
   mvn spring-boot:run
   ```
3. Run automated tests:
   ```bash
   mvn test
   ```
4. Run the 50-request concurrency stress script:
   ```bash
   node concurrency_test.js
   ```

## How Rule 1 (Concurrency) Was Solved
We use database-level pessimistic row locking (`SELECT ... FOR UPDATE` via `@Lock(LockModeType.PESSIMISTIC_WRITE)`) inside a `@Transactional` boundary on the affected theatre rows. When 50 concurrent requests try to hold the same seat at the exact same millisecond, MySQL serializes access to those rows so only the first transaction reads `AVAILABLE` and transitions the seat to `HELD`, while the other 49 transactions immediately see `HELD` and receive `409 Conflict`.
