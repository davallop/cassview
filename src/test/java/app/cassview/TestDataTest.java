package app.cassview;

import com.datastax.oss.driver.api.core.type.DataTypes;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TestDataTest {
    @Test void repeatableAndNonDestructive() {
        var db=new Demo();
        Object[] original=db.data.get(10480).clone();
        var rows=TestData.generate(db,Demo.ORDERS,3,10479,42);
        assertEquals(24,db.data.size());
        assertEquals(rows.getFirst().values(),TestData.generate(db,Demo.ORDERS,3,10479,42).getFirst().values());
        assertTrue(rows.getFirst().cql().contains("IF NOT EXISTS"));
        assertTrue(rows.getFirst().apply(db));
        assertFalse(rows.get(1).apply(db));
        assertArrayEquals(original,db.data.get(10480));
        assertEquals(25,db.data.size());
    }

    @Test void invalidPreview() {
        var db=new Demo();
        var bool=new Table("k","t",List.of(new Field("flag",DataTypes.BOOLEAN,"Partition key")));
        assertThrows(IllegalArgumentException.class,()->TestData.generate(db,bool,3,1,1));
        assertThrows(IllegalArgumentException.class,()->TestData.generate(db,bool,1001,1,1));
        var counters=new Table("k","t",List.of(new Field("ctr",DataTypes.COUNTER,"")));
        assertThrows(IllegalArgumentException.class,()->TestData.generate(db,counters,1,1,1));
    }

    @Test void scalarTypes() {
        var cols=new ArrayList<Field>();
        cols.add(new Field("id",DataTypes.UUID,"Partition key"));
        cols.add(new Field("email",DataTypes.TEXT,""));
        for(var type:List.of(DataTypes.ASCII,DataTypes.BIGINT,DataTypes.BLOB,DataTypes.DATE,
            DataTypes.DECIMAL,DataTypes.DOUBLE,DataTypes.DURATION,DataTypes.FLOAT,DataTypes.INET,
            DataTypes.SMALLINT,DataTypes.TIME,DataTypes.TIMESTAMP,DataTypes.TIMEUUID,DataTypes.TINYINT,
            DataTypes.VARINT)) cols.add(new Field("f"+cols.size(),type,""));
        var result=TestData.generate(new Demo(),new Table("sample","types",cols),2,1,42);
        assertEquals("user1@example.invalid",result.getFirst().values().get("email"));
        assertNotEquals(result.getFirst().values().get("id"),result.getLast().values().get("id"));
    }
}
