package io.tanio.identity.account.application;

import io.tanio.common.data.Settings;
import io.tanio.common.error.ApiException;
import io.tanio.game.data.GameData;
import io.tanio.identity.account.domain.ClientVersion;
import io.tanio.identity.account.domain.Role;
import java.time.Clock;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Who may come in (D106): during maintenance only admins, and only clients that aren't too old. Both are switches in the
 * table setting, so an admin changes them without a restart. The game data version comes from the files of tanio-game, so it
 * changes with a release (D112).
 */
@Component
public class AccessGate {

    private final IntSupplier maintenance;
    private final Supplier<String> minClientVersion;
    private final int gameDataVersion;
    private final Clock clock;

    public AccessGate(Settings settings, Clock clock) {
        this.maintenance = settings.number("maintenance");
        this.minClientVersion = settings.text("client.min-version");
        this.gameDataVersion = GameData.readVersion();
        this.clock = clock;
    }

    /** What the client asks before the login. */
    public ClientConfig config() {
        return new ClientConfig(minClientVersion.get(), isMaintenance(), gameDataVersion, clock.instant());
    }

    /** For a new account: nobody during maintenance. */
    void checkOpen() {
        if (isMaintenance()) {
            throw maintenanceError();
        }
    }

    boolean isOpenFor(Role role) {
        return !isMaintenance() || role == Role.ADMIN;
    }

    void checkOpenFor(Role role) {
        if (!isOpenFor(role)) {
            throw maintenanceError();
        }
    }

    void checkVersion(String clientVersion) {
        ClientVersion lowest = ClientVersion.of(minClientVersion.get());
        if (ClientVersion.of(clientVersion).isOlderThan(lowest)) {
            throw new ApiException(HttpStatus.UPGRADE_REQUIRED, "CLIENT_TOO_OLD",
                    "Please update the game. The version " + clientVersion + " is older than " + lowest);
        }
    }

    static ApiException maintenanceError() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "MAINTENANCE", "The servers are in maintenance. Please come back later");
    }

    private boolean isMaintenance() {
        return maintenance.getAsInt() == 1;
    }
}
