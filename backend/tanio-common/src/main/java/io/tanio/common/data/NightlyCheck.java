package io.tanio.common.data;

import java.util.List;

/**
 * Compares numbers that must match, for example a balance with its history (docs/backend/database.md, section 11). A service
 * gets a check by making a bean of this type; {@link NightlyChecks} runs all of them every night.
 */
public interface NightlyCheck {

    /** Short, for the status page: "wallets". */
    String name();

    /**
     * Only reads, it never repairs anything: a person must find out why.
     *
     * @return one line per problem, for the log. Empty if everything matches
     */
    List<String> problems();
}
