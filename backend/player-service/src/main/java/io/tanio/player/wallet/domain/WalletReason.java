package io.tanio.player.wallet.domain;

/**
 * Why a balance changed. Together with the reference it's unique for each player, so the same thing can never be
 * booked twice. What the reference is: docs/backend/database-schema.md, wallet_tx.
 */
public enum WalletReason {
    PAYMENT, PAYMENT_REVERSAL, PURCHASE, CONVERT, FEATURE_UPGRADE, MATCH_PICKUP, QUEST, REWARD, LEVEL_REWARD,
    GUILD_PAYOUT, GUILD_CREATE, ADMIN
}
