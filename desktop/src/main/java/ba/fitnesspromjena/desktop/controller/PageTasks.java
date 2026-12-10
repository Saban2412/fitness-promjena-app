package ba.fitnesspromjena.desktop.controller;

import java.sql.SQLException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

// Each view owns its requests. Only the latest result can update that view.
// submit and close run on the UI thread.
final class PageTasks {
    interface Work<T> { T execute() throws SQLException; }

    private final Executor worker;
    private final Executor ui;
    private final Runnable denied;
    private long version;
    private boolean closed;

    PageTasks(Executor worker, Executor ui, Runnable denied) {
        this.worker = worker;
        this.ui = ui;
        this.denied = denied;
    }

    <T> void submit(Work<T> work, Consumer<T> success, Runnable failure) {
        if (closed) return;
        long request = ++version;
        worker.execute(() -> {
            try {
                T value = work.execute();
                complete(request, () -> success.accept(value));
            } catch (SecurityException ex) {
                complete(request, denied);
            } catch (SQLException | RuntimeException ex) {
                System.getLogger(PageTasks.class.getName()).log(System.Logger.Level.WARNING,
                        "Trainer request failed: " + ex.getClass().getSimpleName());
                complete(request, failure);
            }
        });
    }

    private void complete(long request, Runnable callback) {
        ui.execute(() -> {
            if (!closed && request == version) callback.run();
        });
    }

    void cancelPending() { version++; }

    void close() { closed = true; }
}
