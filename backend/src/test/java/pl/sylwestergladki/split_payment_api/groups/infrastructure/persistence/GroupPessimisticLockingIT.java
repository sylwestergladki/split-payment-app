package pl.sylwestergladki.split_payment_api.groups.infrastructure.persistence;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import pl.sylwestergladki.split_payment_api.groups.domain.Group;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;
import pl.sylwestergladki.split_payment_api.identity.domain.AppUser;
import pl.sylwestergladki.split_payment_api.identity.infrastructure.persistence.AppUserPersistenceAdapter;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Testcontainers
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
class GroupPessimisticLockingIT {

    @Container
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17")
                    .withDatabaseName("splitpayment")
                    .withUsername("test")
                    .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> 5);
    }

    @Autowired
    private GroupPersistenceAdapter groupAdapter;

    @Autowired
    private AppUserPersistenceAdapter userAdapter;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.setTimeout(20);
    }

    @Test
    void shouldAcquireLockWithinTransaction() {
        Group group = createGroup();

        Group lockedGroup = transactionTemplate.execute(status ->
                groupAdapter.findByIdForUpdate(group.id())
                        .orElseThrow()
        );

        assertThat(lockedGroup).isNotNull();
        assertThat(lockedGroup.id()).isEqualTo(group.id());
        assertThat(lockedGroup.name()).isEqualTo(group.name());
        assertThat(lockedGroup.members()).hasSize(1);
    }

    @Test
    void shouldRejectLockWithoutTransaction() {
        Group group = createGroup();

        assertThatThrownBy(() ->
                groupAdapter.findByIdForUpdate(group.id())
        ).isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void shouldReturnEmptyWhenGroupDoesNotExist() {
        GroupId groupId = new GroupId(UUID.randomUUID());

        var result = transactionTemplate.execute(status ->
                groupAdapter.findByIdForUpdate(groupId)
        );

        assertThat(result).isEmpty();
    }

    @Test
    void shouldBlockConcurrentAccessAndReleaseLockAfterCommit()
            throws Exception {

        verifyLockRelease(false);
    }

    @Test
    void shouldReleaseLockAfterRollback() throws Exception {
        verifyLockRelease(true);
    }

    @Test
    void shouldAllowConcurrentAccessToDifferentGroups()
            throws Exception {

        Group firstGroup = createGroup();
        Group secondGroup = createGroup();

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch firstLockAcquired = new CountDownLatch(1);
        CountDownLatch releaseFirstLock = new CountDownLatch(1);

        try {
            Future<?> firstTransaction = executor.submit(() ->
                    transactionTemplate.executeWithoutResult(status -> {
                        groupAdapter.findByIdForUpdate(firstGroup.id())
                                .orElseThrow();

                        firstLockAcquired.countDown();

                        awaitLatch(releaseFirstLock);
                    })
            );

            awaitLatch(firstLockAcquired);

            Future<Group> secondTransaction = executor.submit(() ->
                    transactionTemplate.execute(status ->
                            groupAdapter.findByIdForUpdate(secondGroup.id())
                                    .orElseThrow()
                    )
            );

            Group lockedGroup = secondTransaction.get(
                    5,
                    TimeUnit.SECONDS
            );

            assertThat(lockedGroup.id())
                    .isEqualTo(secondGroup.id());

            assertThat(firstTransaction.isDone()).isFalse();

            releaseFirstLock.countDown();

            firstTransaction.get(5, TimeUnit.SECONDS);
        } finally {
            releaseFirstLock.countDown();
            shutdownExecutor(executor);
        }
    }

    @Test
    void shouldFailWhenLockTimeoutIsExceeded() throws Exception {
        Group group = createGroup();

        ExecutorService executor = Executors.newSingleThreadExecutor();

        CountDownLatch firstLockAcquired = new CountDownLatch(1);
        CountDownLatch releaseFirstLock = new CountDownLatch(1);

        try {
            Future<?> firstTransaction = executor.submit(() ->
                    transactionTemplate.executeWithoutResult(status -> {
                        groupAdapter.findByIdForUpdate(group.id())
                                .orElseThrow();

                        firstLockAcquired.countDown();

                        awaitLatch(releaseFirstLock);
                    })
            );

            awaitLatch(firstLockAcquired);

            assertThatThrownBy(() ->
                    transactionTemplate.executeWithoutResult(status -> {
                        jdbcTemplate.execute(
                                "SET LOCAL lock_timeout = '500ms'"
                        );

                        groupAdapter.findByIdForUpdate(group.id())
                                .orElseThrow();
                    })
            ).isInstanceOf(PessimisticLockingFailureException.class);

            assertThat(firstTransaction.isDone()).isFalse();

            releaseFirstLock.countDown();

            firstTransaction.get(5, TimeUnit.SECONDS);

            Group lockedGroup = transactionTemplate.execute(status ->
                    groupAdapter.findByIdForUpdate(group.id())
                            .orElseThrow()
            );

            assertThat(lockedGroup.id()).isEqualTo(group.id());
        } finally {
            releaseFirstLock.countDown();
            shutdownExecutor(executor);
        }
    }

    private void verifyLockRelease(boolean rollback)
            throws Exception {

        Group group = createGroup();

        AppUser additionalMember = createUser();

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch releaseFirstLock = new CountDownLatch(1);

        CompletableFuture<Integer> firstBackendPid =
                new CompletableFuture<>();

        CompletableFuture<Integer> secondBackendPid =
                new CompletableFuture<>();

        try {
            Future<?> firstTransaction = executor.submit(() ->
                    transactionTemplate.executeWithoutResult(status -> {
                        Group lockedGroup = groupAdapter
                                .findByIdForUpdate(group.id())
                                .orElseThrow();

                        lockedGroup.addMember(additionalMember.id());

                        groupAdapter.save(lockedGroup);

                        firstBackendPid.complete(currentBackendPid());

                        awaitLatch(releaseFirstLock);

                        if (rollback) {
                            status.setRollbackOnly();
                        }
                    })
            );

            int firstPid = firstBackendPid.get(
                    5,
                    TimeUnit.SECONDS
            );

            Future<Group> secondTransaction = executor.submit(() ->
                    transactionTemplate.execute(status -> {
                        secondBackendPid.complete(currentBackendPid());

                        return groupAdapter.findByIdForUpdate(group.id())
                                .orElseThrow();
                    })
            );

            int secondPid = secondBackendPid.get(
                    5,
                    TimeUnit.SECONDS
            );

            assertThat(firstPid).isNotEqualTo(secondPid);

            awaitDatabaseBlocking(
                    firstPid,
                    secondPid,
                    Duration.ofSeconds(5)
            );

            assertThat(firstTransaction.isDone()).isFalse();
            assertThat(secondTransaction.isDone()).isFalse();

            releaseFirstLock.countDown();

            firstTransaction.get(5, TimeUnit.SECONDS);

            Group lockedGroup = secondTransaction.get(
                    5,
                    TimeUnit.SECONDS
            );

            assertThat(lockedGroup.id()).isEqualTo(group.id());

            assertThat(lockedGroup.hasMember(additionalMember.id()))
                    .isEqualTo(!rollback);

            Group persistedGroup = groupAdapter.findById(group.id())
                    .orElseThrow();

            assertThat(persistedGroup.hasMember(additionalMember.id()))
                    .isEqualTo(!rollback);

            assertThat(persistedGroup.members())
                    .hasSize(rollback ? 1 : 2);
        } finally {
            releaseFirstLock.countDown();
            shutdownExecutor(executor);
        }
    }

    private int currentBackendPid() {
        Integer pid = jdbcTemplate.queryForObject(
                "SELECT pg_backend_pid()",
                Integer.class
        );

        assertThat(pid).isNotNull();

        return pid;
    }

    private void awaitDatabaseBlocking(
            int blockingPid,
            int blockedPid,
            Duration timeout
    ) throws InterruptedException {

        long deadline = System.nanoTime() + timeout.toNanos();

        while (System.nanoTime() < deadline) {
            Boolean blocked = jdbcTemplate.queryForObject(
                    """
                    SELECT ? = ANY(pg_blocking_pids(?))
                    """,
                    Boolean.class,
                    blockingPid,
                    blockedPid
            );

            if (Boolean.TRUE.equals(blocked)) {
                return;
            }

            TimeUnit.MILLISECONDS.sleep(25);
        }

        throw new AssertionError(
                "Transaction " + blockedPid
                        + " was not blocked by transaction "
                        + blockingPid
        );
    }

    private void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(15, TimeUnit.SECONDS)) {
                throw new AssertionError(
                        "Timeout while waiting for latch"
                );
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Thread was interrupted",
                    exception
            );
        }
    }

    private void shutdownExecutor(ExecutorService executor)
            throws InterruptedException {

        executor.shutdown();

        if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
            executor.shutdownNow();

            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS))
                    .isTrue();
        }
    }

    private AppUser createUser() {
        String uniqueId = UUID.randomUUID().toString();

        return userAdapter.save(
                AppUser.register(
                        "keycloak-" + uniqueId,
                        uniqueId + "@example.com",
                        "Test User"
                )
        );
    }

    private Group createGroup() {
        AppUser user = createUser();

        return groupAdapter.save(
                Group.create(
                        "Test group " + UUID.randomUUID(),
                        user.id()
                )
        );
    }
}