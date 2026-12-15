package io.tanio.common.data;

import javax.persistence.MappedSuperclass;
import javax.persistence.PostLoad;
import javax.persistence.PostPersist;
import javax.persistence.Transient;
import org.springframework.data.domain.Persistable;

/**
 * Base class of entities whose id isn't made by MySQL (for example "account_id").
 * Without it, Spring Data runs an extra SELECT before every insert.
 */
@MappedSuperclass
public abstract class AssignedIdEntity<ID> implements Persistable<ID> {

    @Transient
    private boolean stored;

    @Override
    public boolean isNew() {
        return !stored;
    }

    @PostLoad
    @PostPersist
    void markStored() {
        stored = true;
    }
}
