package io.tanio.player.shop.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** What the player wears and takes into battle. The numbers are ids of item_def; empty = the standard look. */
@Entity
@Table(name = "loadout")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Loadout extends AssignedIdEntity<Long> {

    @Id
    private Long accountId;
    private Long avatarItemId;
    private Long cannonShapeItemId;
    private Long skinItemId;
    @Column(name = "slot1_item_id")
    private Long slot1ItemId;
    @Column(name = "slot2_item_id")
    private Long slot2ItemId;
    @Column(name = "slot3_item_id")
    private Long slot3ItemId;
    @Column(name = "slot4_item_id")
    private Long slot4ItemId;

    public static Loadout standard(Long accountId) {
        Loadout loadout = new Loadout();
        loadout.accountId = accountId;
        return loadout;
    }

    @Override
    public Long getId() {
        return accountId;
    }

    /** @return true if something is different now */
    public boolean changeLook(Long avatar, Long cannonShape, Long skin) {
        boolean different = !Objects.equals(avatar, avatarItemId) || !Objects.equals(cannonShape, cannonShapeItemId)
                || !Objects.equals(skin, skinItemId);
        avatarItemId = avatar;
        cannonShapeItemId = cannonShape;
        skinItemId = skin;
        return different;
    }

    /** @param items always 4 */
    public void changeSlots(List<Long> items) {
        slot1ItemId = items.get(0);
        slot2ItemId = items.get(1);
        slot3ItemId = items.get(2);
        slot4ItemId = items.get(3);
    }

    /** @return true if the player was wearing it */
    public boolean takeOff(Long lookItemId) {
        return changeLook(lookItemId.equals(avatarItemId) ? null : avatarItemId,
                lookItemId.equals(cannonShapeItemId) ? null : cannonShapeItemId,
                lookItemId.equals(skinItemId) ? null : skinItemId);
    }

    public List<Long> slots() {
        return Arrays.asList(slot1ItemId, slot2ItemId, slot3ItemId, slot4ItemId);
    }
}
