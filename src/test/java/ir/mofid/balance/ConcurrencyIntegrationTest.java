package ir.mofid.balance;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

public class ConcurrencyIntegrationTest extends AbstractPostgresIntegrationTest {

    private static final int WORKERS = 32;
    private static final long FUTURE_TIMEOUT_SECONDS = 60L;

    private <T> List<T> runConcurrently(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(WORKERS);
        CyclicBarrier barrier = new CyclicBarrier(tasks.size());
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    barrier.await(30, TimeUnit.SECONDS);
                    return task.call();
                }));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(FUTURE_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentCreditsOnSameAccountLoseNoUpdates() throws Exception {
        createAccount("acc-cc");
        int perWorker = 40;
        List<Callable<ResponseEntity<Map<String, Object>>>> tasks = new ArrayList<>();
        for (int w = 0; w < WORKERS; w++) {
            int worker = w;
            tasks.add(() -> {
                ResponseEntity<Map<String, Object>> last = null;
                for (int i = 0; i < perWorker; i++) {
                    last = post("/api/v1/accounts/acc-cc/credit", Map.of(
                            "transactionId", "tx-cc-" + worker + "-" + i,
                            "amount", 1));
                }
                return last;
            });
        }
        for (ResponseEntity<Map<String, Object>> response : runConcurrently(tasks)) {
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }
        assertThat(balanceOf("acc-cc")).isEqualTo(32L * perWorker);
        assertThat(balanceViaApi("acc-cc")).isEqualTo(32L * perWorker);
    }

    @Test
    void concurrentDebitsOnSameAccountLoseNoUpdates() throws Exception {
        createAccount("acc-cd");
        post("/api/v1/accounts/acc-cd/credit", Map.of(
                "transactionId", "tx-seed",
                "amount", 100000));
        int perWorker = 40;
        List<Callable<ResponseEntity<Map<String, Object>>>> tasks = new ArrayList<>();
        for (int w = 0; w < WORKERS; w++) {
            int worker = w;
            tasks.add(() -> {
                ResponseEntity<Map<String, Object>> last = null;
                for (int i = 0; i < perWorker; i++) {
                    last = post("/api/v1/accounts/acc-cd/debit", Map.of(
                            "transactionId", "tx-cd-" + worker + "-" + i,
                            "amount", 1));
                }
                return last;
            });
        }
        for (ResponseEntity<Map<String, Object>> response : runConcurrently(tasks)) {
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }
        assertThat(balanceOf("acc-cd")).isEqualTo(100000L - 32L * perWorker);
    }

    @Test
    void concurrentDebitsExceedingBalanceNeverGoNegative() throws Exception {
        createAccount("acc-ce");
        post("/api/v1/accounts/acc-ce/credit", Map.of(
                "transactionId", "tx-seed2",
                "amount", 1000));
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger conflictCount = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(WORKERS);
        int perWorker = 40;
        CyclicBarrier barrier = new CyclicBarrier(WORKERS);
        List<Runnable> runners = new ArrayList<>();
        for (int w = 0; w < WORKERS; w++) {
            int worker = w;
            runners.add(() -> {
                try {
                    barrier.await(30, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
                for (int i = 0; i < 40; i++) {
                    ResponseEntity<Map<String, Object>> response =
                            post("/api/v1/accounts/acc-ce/debit", Map.of(
                                    "transactionId", "tx-ce-" + worker + "-" + i,
                                    "amount", 10));
                    if (response.getStatusCode() == HttpStatus.OK) {
                        successCount.incrementAndGet();
                    } else if (response.getStatusCode() == HttpStatus.CONFLICT) {
                        conflictCount.incrementAndGet();
                    } else {
                        throw new AssertionError("Unexpected status: " + response.getStatusCode());
                    }
                }
            });
        }
        for (Runnable r : runners) {
            pool.execute(r);
        }
        pool.shutdown();
        try {
            pool.awaitTermination(FUTURE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        assertThat(successCount.get()).isEqualTo(100);
        assertThat(conflictCount.get()).isEqualTo(1180L);
        assertThat(balanceOf("acc-ce")).isZero();
    }

    @Test
    void operationsOnIndependentAccountsAllSucceed() throws Exception {
        int accounts = 16;
        for (int i = 0; i < accounts; i++) {
            createAccount("acc-ind-" + i);
        }
        List<Callable<ResponseEntity<Map<String, Object>>>> tasks = new ArrayList<>();
        for (int w = 0; w < WORKERS; w++) {
            int worker = w;
            tasks.add(() -> {
                String accountId = "acc-ind-" + (worker % accounts);
                ResponseEntity<Map<String, Object>> last = null;
                for (int i = 0; i < 40; i++) {
                    last = post("/api/v1/accounts/" + accountId + "/credit", Map.of(
                            "transactionId", "tx-ind-" + worker + "-" + i,
                            "amount", 5));
                }
                return last;
            });
        }
        for (ResponseEntity<Map<String, Object>> response : runConcurrently(tasks)) {
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }
        long perAccount = (WORKERS / accounts) * 40L * 5L;
        for (int i = 0; i < accounts; i++) {
            assertThat(balanceOf("acc-ind-" + i)).isEqualTo(perAccount);
        }
    }

    @Test
    void concurrentDuplicateRequestsApplyExactlyOnce() throws Exception {
        createAccount("acc-dup");
        List<Callable<ResponseEntity<Map<String, Object>>>> tasks = new ArrayList<>();
        for (int w = 0; w < WORKERS; w++) {
            tasks.add(() -> post("/api/v1/accounts/acc-dup/credit", Map.of(
                    "transactionId", "tx-same",
                    "amount", 100)));
        }
        int appliedCount = 0;
        int replayCount = 0;
        for (ResponseEntity<Map<String, Object>> response : runConcurrently(tasks)) {
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            if (Boolean.TRUE.equals(response.getBody().get("applied"))) {
                appliedCount++;
            } else {
                replayCount++;
                assertThat(((Number) response.getBody().get("resultingBalance")).longValue())
                        .isEqualTo(100L);
            }
        }
        assertThat(appliedCount).isEqualTo(1);
        assertThat(replayCount).isEqualTo(31);
        assertThat(balanceOf("acc-dup")).isEqualTo(100L);
        assertThat(claimCount("tx-same")).isEqualTo(1);
    }

    @Test
    void concurrentSameTransactionIdWithDifferentPayloadsConflicts() throws Exception {
        createAccount("acc-mix");
        List<Callable<ResponseEntity<Map<String, Object>>>> tasks = new ArrayList<>();
        for (int w = 0; w < WORKERS; w++) {
            int amount = w % 2 == 0 ? 100 : 200;
            tasks.add(() -> post("/api/v1/accounts/acc-mix/credit", Map.of(
                    "transactionId", "tx-mix",
                    "amount", amount)));
        }
        int successCount = 0;
        int conflictCount = 0;
        for (ResponseEntity<Map<String, Object>> response : runConcurrently(tasks)) {
            if (response.getStatusCode() == HttpStatus.OK) {
                successCount++;
            } else if (response.getStatusCode() == HttpStatus.CONFLICT) {
                conflictCount++;
                assertThat(response.getBody().get("code"))
                        .isEqualTo("DUPLICATE_TRANSACTION_CONFLICT");
            } else {
                throw new AssertionError("Unexpected status: " + response.getStatusCode());
            }
        }
        assertThat(successCount + conflictCount).isEqualTo(32);
        assertThat(successCount).isGreaterThanOrEqualTo(1);
        assertThat(conflictCount).isGreaterThanOrEqualTo(1);
        assertThat(balanceOf("acc-mix")).isIn(100L, 200L);
        assertThat(claimCount("tx-mix")).isEqualTo(1);
    }

    @Test
    void oppositeDirectionTransfersSerializeWithoutDeadlock() throws Exception {
        createAccount("acc-o1");
        createAccount("acc-o2");
        post("/api/v1/accounts/acc-o1/credit", Map.of(
                "transactionId", "tx-o-seed1",
                "amount", 500));
        post("/api/v1/accounts/acc-o2/credit", Map.of(
                "transactionId", "tx-o-seed2",
                "amount", 500));
        int rounds = 50;
        for (int round = 0; round < rounds; round++) {
            int r = round;
            List<Callable<ResponseEntity<Map<String, Object>>>> tasks = List.of(
                    () -> post("/api/v1/transfers", Map.of(
                            "transactionId", "tx-o1-" + r,
                            "sourceAccountId", "acc-o1",
                            "destinationAccountId", "acc-o2",
                            "amount", 1)),
                    () -> post("/api/v1/transfers", Map.of(
                            "transactionId", "tx-o2-" + r,
                            "sourceAccountId", "acc-o2",
                            "destinationAccountId", "acc-o1",
                            "amount", 1)));
            for (ResponseEntity<Map<String, Object>> response : runConcurrently(tasks)) {
                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            }
        }
        assertThat(balanceOf("acc-o1") + balanceOf("acc-o2")).isEqualTo(1000L);
    }

    @Test
    void randomishConcurrentMixConservesMoney() throws Exception {
        createAccount("acc-m1");
        createAccount("acc-m2");
        createAccount("acc-m3");
        for (String id : List.of("acc-m1", "acc-m2", "acc-m3")) {
            post("/api/v1/accounts/" + id + "/credit", Map.of(
                    "transactionId", "tx-seed-" + id,
                    "amount", 100000));
        }
        long initialTotal = 300000L;
        List<Callable<ResponseEntity<Map<String, Object>>>> tasks = new ArrayList<>();
        String[] accounts = {"acc-m1", "acc-m2", "acc-m3"};
        for (int w = 0; w < WORKERS; w++) {
            int worker = w;
            tasks.add(() -> {
                ResponseEntity<Map<String, Object>> last = null;
                for (int i = 0; i < 30; i++) {
                    String from = accounts[(worker + i) % 3];
                    String to = accounts[(worker + i + 1) % 3];
                    String txId = "tx-mix-" + worker + "-" + i;
                    if (i % 3 == 0) {
                        last = post("/api/v1/accounts/" + from + "/credit", Map.of(
                                "transactionId", txId,
                                "amount", 10));
                    } else if (i % 3 == 1) {
                        last = post("/api/v1/accounts/" + from + "/debit", Map.of(
                                "transactionId", txId,
                                "amount", 10));
                    } else {
                        last = post("/api/v1/transfers", Map.of(
                                "transactionId", txId,
                                "sourceAccountId", from,
                                "destinationAccountId", to,
                                "amount", 10));
                    }
                }
                return last;
            });
        }
        for (ResponseEntity<Map<String, Object>> response : runConcurrently(tasks)) {
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }
        long expectedCredits = 3200L;
        long expectedDebits = 3200L;
        long total = balanceOf("acc-m1") + balanceOf("acc-m2") + balanceOf("acc-m3");
        assertThat(total).isEqualTo(initialTotal + expectedCredits - expectedDebits);
    }
}
