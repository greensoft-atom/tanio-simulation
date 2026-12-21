package io.tanio.player.shop.domain;

/** What an item is, and so what happens when a player gets it (docs/backend/economy-and-shop.md, section 4). */
public enum ItemCategory {
    /** Gives exp at once. attributes: {"exp": 500}. */
    EXP_BOX,
    /** Three kinds of looks: owned forever, one of each kind is worn. */
    CANNON_SHAPE, AVATAR, SKIN,
    /** Used up in battle. The only category with a quantity in the inventory. */
    EQUIPMENT,
    /** Is opened at once. attributes: what is in it, in the format of {@code Reward}. */
    PACKAGE,
    /** Unlocks a tank class. attributes: {"class": "TripleCanon"}. */
    TANK_CLASS;

    public boolean isLook() {
        return this == CANNON_SHAPE || this == AVATAR || this == SKIN;
    }

    /** Buying or getting several at once makes sense. */
    public boolean isCountable() {
        return this == EQUIPMENT || this == EXP_BOX;
    }
}
