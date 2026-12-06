package io.argorand.poc.dcpass.service;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Rebuilds {@code agency_catalog} and {@code supplier_catalog} from the PASS tables.
 * Overlapping requests coalesce into one refresh, then one more if a write arrived while it ran.
 */
@Service
public class CatalogRefreshService {

    private static final Logger LOG = LoggerFactory.getLogger(CatalogRefreshService.class);

    private static final String AGENCY_CATALOG = "agency_catalog";
    private static final String SUPPLIER_CATALOG = "supplier_catalog";

    private final DataSource dataSource;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "catalog-refresh");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean refreshRequested = new AtomicBoolean(false);
    private final AtomicBoolean refreshing = new AtomicBoolean(false);
    private final Object refreshLock = new Object();

    public CatalogRefreshService(JdbcTemplate jdbcTemplate) {
        DataSource source = jdbcTemplate.getDataSource();
        if (source == null) {
            throw new IllegalStateException("DataSource is required to refresh catalogs");
        }
        this.dataSource = source;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void refreshOnStartup() {
        requestRefresh();
    }

    @Scheduled(fixedDelay = 180_000, initialDelay = 180_000)
    public void refreshOnSchedule() {
        requestRefresh();
    }

    /**
     * Ask for a refresh. When a transaction is active, the refresh runs after it commits.
     */
    public void requestRefresh() {
        if (TransactionSynchronizationManager.isSynchronizationActive() && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        enqueue();
                    }
                }
            );
            return;
        }
        enqueue();
    }

    /**
     * Refresh both views on the calling thread. Used by tests that need the catalogs up to date immediately.
     */
    public void refreshNow() {
        refreshBoth();
    }

    private void enqueue() {
        refreshRequested.set(true);
        startIfIdle();
    }

    private void startIfIdle() {
        if (!refreshing.compareAndSet(false, true)) {
            return;
        }
        executor.execute(this::drain);
    }

    private void drain() {
        try {
            while (refreshRequested.getAndSet(false)) {
                refreshBoth();
            }
        } catch (RuntimeException exception) {
            LOG.warn("Catalog refresh failed: {}", exception.getMessage());
        } finally {
            refreshing.set(false);
            if (refreshRequested.get()) {
                startIfIdle();
            }
        }
    }

    private void refreshBoth() {
        synchronized (refreshLock) {
            LOG.debug("Refreshing agency and supplier catalogs");
            for (int attempt = 1; ; attempt++) {
                try {
                    refreshView(AGENCY_CATALOG);
                    refreshView(SUPPLIER_CATALOG);
                    return;
                } catch (RuntimeException exception) {
                    if (attempt >= 10 || !missingCatalog(exception)) {
                        throw exception;
                    }
                    LOG.debug("Catalog views are not ready (attempt {}), retrying", attempt);
                    try {
                        Thread.sleep(500L);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw exception;
                    }
                }
            }
        }
    }

    /**
     * Dev startup refreshes before asynchronous Liquibase has created the views.
     */
    private static boolean missingCatalog(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.contains("does not exist")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    /**
     * {@code REFRESH MATERIALIZED VIEW CONCURRENTLY} cannot run inside a transaction block.
     */
    private void refreshView(String viewName) {
        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(true);
            try (Statement statement = connection.createStatement()) {
                statement.execute("REFRESH MATERIALIZED VIEW CONCURRENTLY " + viewName);
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Failed to refresh " + viewName, exception);
        }
    }
}
