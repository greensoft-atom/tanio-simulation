package io.tanio.identity.admin.application;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.Transactions;
import io.tanio.common.events.AccountStatus;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.identity.account.application.AccountDetails;
import io.tanio.identity.account.application.AccountInfo;
import io.tanio.identity.account.application.AccountService;
import io.tanio.identity.account.application.NewPassword;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** What an admin can do with accounts. Every change and its row in the admin history are one transaction. */
@Service
@RequiredArgsConstructor
public class AdminAccountService {

    private static final String ACCOUNT = "ACCOUNT";

    private final AccountService accounts;
    private final AdminAudit audit;
    private final Transactions transactions;

    public PageResponse<AccountInfo> search(String username, AccountStatus status, PageQuery page) {
        return accounts.search(username, status, page);
    }

    public AccountDetails details(Long accountId) {
        return accounts.details(accountId);
    }

    public AccountDetails ban(AdminCall by, Long accountId, Instant until) {
        return transactions.run(() -> {
            accounts.ban(accountId, by.getReason(), until, by.getAdminId());
            audit.write(by, "ACCOUNT_BAN", ACCOUNT, accountId, "until", until);
            return accounts.details(accountId);
        });
    }

    public AccountDetails unban(AdminCall by, Long accountId) {
        return transactions.run(() -> {
            accounts.unban(accountId, by.getAdminId());
            audit.write(by, "ACCOUNT_UNBAN", ACCOUNT, accountId);
            return accounts.details(accountId);
        });
    }

    public AccountDetails logout(AdminCall by, Long accountId) {
        return transactions.run(() -> {
            int devices = accounts.logoutEverywhere(accountId);
            audit.write(by, "ACCOUNT_LOGOUT", ACCOUNT, accountId, "devices", devices);
            return accounts.details(accountId);
        });
    }

    /** @return the new password. It's shown once and can't be read again */
    public String resetPassword(AdminCall by, Long accountId) {
        NewPassword password = accounts.randomPassword(); // slow on purpose, so before the transaction
        transactions.run(() -> {
            accounts.resetPassword(accountId, password);
            audit.write(by, "ACCOUNT_PASSWORD_RESET", ACCOUNT, accountId);
        });
        return password.getText();
    }
}
