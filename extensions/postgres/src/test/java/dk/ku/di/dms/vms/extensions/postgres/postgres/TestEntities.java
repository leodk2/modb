package dk.ku.di.dms.vms.extensions.postgres.postgres;

import dk.ku.di.dms.vms.modb.api.annotations.VmsIndex;
import dk.ku.di.dms.vms.modb.api.annotations.VmsTable;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import java.util.Date;

@Entity
@VmsTable(name = "test")
class ClassWithSecondaryIndex {
    @Id
    @GeneratedValue
    public int id;
    @Column
    public String text;
    @Column
    @VmsIndex(name = "idx_creation")
    public Date creation;
    @Id
    @VmsIndex(name = "idx_tid")
    public long tid;
}

@Entity
@VmsTable(name = "test")
class ClassWithSecondaryCompositeIndex {
    @Id
    @GeneratedValue
    public int id;
    @Column
    public String text;
    @Column
    @VmsIndex(name = "idx_composite")
    public Date creation;
    @Id
    @VmsIndex(name = "idx_composite")
    public long tid;
}

@Entity
@VmsTable(name = "test")
class ClassWithoutSecondaryIndex {
    @Id
    public int id;
    @Column
    public String text;
    @Column
    public Date creation;
}
