package io.tanio.identity.admin.application;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.web.PageResponse;
import io.tanio.identity.account.application.AccountDetails;
import io.tanio.identity.account.application.AccountInfo;
import io.tanio.identity.account.application.AccountService;
import io.tanio.identity.account.application.NewPassword;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** What an admin can do with accounts. Every change and its row in the admin history are one transaction. */
@Service
public class AdminAccountService {

    private static final String ACCOUNT = "ACCOUNT";

    private final AccountService accounts;
    private final AdminAudit audit;
    private final TransactionTemplate transaction;

    AdminAccountService(AccountService accounts, AdminAudit audit, PlatformTransactionManager transactions) {
        this.accounts = accounts;
        this.audit = audit;
        this.transaction = new TransactionTemplate(transactions);
    }

    public PageResponse<AccountInfo> search(String username, String status, Long cursor, int limit) {
        return accounts.search(username, status, cursor, limit);
    }

    public AccountDetails details(Long accountId) {
        return accounts.details(accountId);
    }

    @Transactional
    public AccountDetails ban(AdminCall by, Long accountId, Instant until) {
        accounts.ban(accountId, by.getReason(), until, by.getAdminId());
        audit.write(by, "ACCOUNT_BAN", ACCOUNT, accountId, "until", until);
        return accounts.details(accountId);
    }

    @Transactional
    public AccountDetails unban(AdminCall by, Long accountId) {
        accounts.unban(accountId, by.getAdminId());
        audit.write(by, "ACCOUNT_UNBAN", ACCOUNT, accountId);
        return accounts.details(accountId);
    }

    @Transactional
    public AccountDetails logout(AdminCall by, Long accountId) {
        int devices = accounts.logoutEverywhere(accountId);
        audit.write(by, "ACCOUNT_LOGOUT", ACCOUNT, accountId, "devices", devices);
        return accounts.details(accountId);
    }

    /** @return the new password. It's shown once and can't be read again */
    public String resetPassword(AdminCall by, Long accountId) {
        NewPassword password = accounts.randomPassword(); // slow on purpose, so before the transaction
        transaction.executeWithoutResult(status -> {
            accounts.resetPassword(accountId, password);
            audit.write(by, "ACCOUNT_PASSWORD_RESET", ACCOUNT, accountId);
        });
        return password.getText();
    }
}
