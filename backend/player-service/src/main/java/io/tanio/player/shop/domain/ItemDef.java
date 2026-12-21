package io.tanio.player.shop.domain;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A row of item_def as it is in the table. The code works with {@link Item}, which is the checked form of it. */
@Entity
@Table(name = "item_def")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class ItemDef {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private ItemCategory category;
    private String code;
    @Column(columnDefinition = "json")
    private String name;
    @Column(columnDefinition = "json")
    private String attributes;
    private Boolean stackable;
    private Integer requiredLevel;
    private Boolean enabled;
}
