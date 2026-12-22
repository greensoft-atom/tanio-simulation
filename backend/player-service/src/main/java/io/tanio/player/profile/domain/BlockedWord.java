package io.tanio.player.profile.domain;

import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A word that a nickname must not contain. Rows are written with SQL, the code only reads them. */
@Entity
@Table(name = "blocked_word")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PACKAGE)
public class BlockedWord {

    @Id
    private String word;
    /** True: refused only as the complete name. For short words that are part of normal words. */
    private Boolean wholeName;
    private Instant createdAt;
}
