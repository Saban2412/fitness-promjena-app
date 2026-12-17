package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcClientDao;
import ba.fitnesspromjena.core.dao.JdbcNotificationDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.model.TrainerNotification;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

public final class NotificationService {
    private final TransactionManager transactions;
    private final UserDao users;
    private final AccountService accounts;
    private final JdbcClientDao clients = new JdbcClientDao();
    private final JdbcNotificationDao notifications = new JdbcNotificationDao();

    public NotificationService(TransactionManager transactions, UserDao users, AccountService accounts) {
        this.transactions = transactions;
        this.users = users;
        this.accounts = accounts;
    }

    private long requireTrainer(Connection c, AuthenticatedUser actor) throws SQLException {
        long id = AccessPolicy.require(actor, AccessPolicy.Action.VIEW_NOTIFICATIONS).id();
        if (!clients.lockTrainer(c, id) || users.findById(c, id).filter(accounts::canSignIn).isEmpty())
            throw new AccessPolicy.AccessDeniedException();
        return id;
    }

    public long unread(AuthenticatedUser actor) throws SQLException {
        return transactions.execute(c -> notifications.unread(c, requireTrainer(c, actor)));
    }

    public List<TrainerNotification> list(AuthenticatedUser actor) throws SQLException {
        return transactions.execute(c -> notifications.list(c, requireTrainer(c, actor)));
    }

    public List<TrainerNotification> markRead(AuthenticatedUser actor, List<Long> ids) throws SQLException {
        var selected = List.copyOf(ids);
        return transactions.execute(c -> {
            long owner = requireTrainer(c, actor);
            notifications.markRead(c, owner, selected);
            return notifications.list(c, owner);
        });
    }
}
