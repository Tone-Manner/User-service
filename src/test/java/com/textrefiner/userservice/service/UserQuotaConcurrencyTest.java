package com.textrefiner.userservice.service;

import com.textrefiner.userservice.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 쿼터 동시성 통합 테스트. **실제 MySQL(users_db)** 이 필요하다(기존 contextLoads 테스트와 같은 전제).
 * 테스트마다 고유한 이메일을 쓰고 종료 시 자기 행만 삭제하므로 기존 데이터에는 영향이 없다.
 */
@SpringBootTest
class UserQuotaConcurrencyTest {

    private static final int THREADS = 20;

    @Autowired UserService userService;
    @Autowired ChatRoomQuotaService quotaService;
    @Autowired UserRepository userRepository;
    @Autowired JdbcTemplate jdbc;

    private final String email = "quota-it-" + UUID.randomUUID() + "@example.com";

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from chat_room_quota_usage where email = ?", email);
        jdbc.update("delete from users where email = ?", email);
    }

    /** 모든 작업을 동시에 시작시키고 결과를 모은다(예외가 나면 테스트가 실패하도록 get()에서 전파). */
    private <T> List<T> runConcurrently(int count, java.util.function.IntFunction<Callable<T>> taskFactory) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Callable<T> task = taskFactory.apply(i);
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return task.call();
            }));
        }
        try {
            ready.await();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) results.add(f.get());
            return results;
        } finally {
            // 예외로 끝나도 남은 작업이 정리(@AfterEach) 이후에 DB를 건드리지 않도록 풀을 종료하고 기다린다
            go.countDown();
            pool.shutdown();
            pool.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS);
        }
    }

    private int chatRoomCount() {
        return userRepository.findByEmail(email).orElseThrow().getChatRoomCount();
    }

    private int usageRows() {
        return jdbc.queryForObject("select count(*) from chat_room_quota_usage where email = ?", Integer.class, email);
    }

    @Test
    @DisplayName("서로 다른 방 20개를 동시에 확보해도 무료 한도(4개)를 넘지 않는다")
    void concurrentReservesNeverExceedFreeLimit() throws Exception {
        List<Boolean> results = runConcurrently(THREADS, i -> () -> quotaService.reserve(email, 1000L + i));

        assertThat(results.stream().filter(b -> b).count()).isEqualTo(4);
        assertThat(chatRoomCount()).isEqualTo(4);
        assertThat(usageRows()).isEqualTo(4);
    }

    @Test
    @DisplayName("같은 방에 대한 확보 요청이 동시에 와도 카운트는 1만 증가한다(멱등)")
    void concurrentReservesForSameRoomCountOnce() throws Exception {
        List<Boolean> results = runConcurrently(THREADS, i -> () -> quotaService.reserve(email, 2000L));

        assertThat(results).allMatch(b -> b);
        assertThat(chatRoomCount()).isEqualTo(1);
        assertThat(usageRows()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 방을 동시에 여러 번 반환해도 카운트는 1만 감소한다(멱등)")
    void concurrentReleasesDecrementOnce() throws Exception {
        quotaService.reserve(email, 3000L);
        quotaService.reserve(email, 3001L);
        assertThat(chatRoomCount()).isEqualTo(2);

        runConcurrently(THREADS, i -> () -> {
            quotaService.release(email, 3000L);
            return null;
        });

        assertThat(chatRoomCount()).isEqualTo(1);
        assertThat(usageRows()).isEqualTo(1);
    }

    @Test
    @DisplayName("한도를 다 쓴 뒤 방 하나를 반환하면 새 방을 다시 확보할 수 있다")
    void releaseRestoresQuota() {
        for (long room = 4000; room < 4004; room++) {
            assertThat(quotaService.reserve(email, room)).isTrue();
        }
        assertThat(quotaService.reserve(email, 4004L)).isFalse();

        quotaService.release(email, 4000L);

        assertThat(chatRoomCount()).isEqualTo(3);
        assertThat(quotaService.reserve(email, 4004L)).isTrue();
        assertThat(chatRoomCount()).isEqualTo(4);
    }

    @Test
    @DisplayName("프로필 최초 생성이 동시에 일어나도 예외 없이 행 1개만 만들어진다")
    void concurrentFirstProfileCreationCreatesOneRow() throws Exception {
        runConcurrently(THREADS, i -> () -> userService.getUserProfile(email));

        Integer rows = jdbc.queryForObject("select count(*) from users where email = ?", Integer.class, email);
        assertThat(rows).isEqualTo(1);
    }
}
