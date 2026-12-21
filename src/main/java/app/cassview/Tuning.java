package app.cassview;

import com.datastax.oss.driver.api.core.config.DriverConfigLoader;
import static com.datastax.oss.driver.api.core.config.DefaultDriverOption.*;
import java.time.Duration;

record Tuning(int connect,int request,int schema,int pageSize,int cacheMiB) {
    static final Tuning DEFAULT=new Tuning(5,2,20,50,8);
    Tuning {
        if(connect<1||connect>120||request<1||request>600||schema<1||schema>600||
                pageSize<10||pageSize>500||cacheMiB<1||cacheMiB>64)
            throw new IllegalArgumentException("Connection setting outside the allowed range.");
    }
    static Tuning load(Library library) {
        try {
            return new Tuning(library.number("connect",5,1,120),library.number("request",2,1,600),
                    library.number("schema",20,1,600),library.number("pageSize",50,10,500),
                    library.number("cacheMiB",8,1,64));
        } catch(IllegalArgumentException ex){return DEFAULT;}
    }
    void save(Library library) throws java.sql.SQLException {
        library.set("connect",""+connect);library.set("request",""+request);library.set("schema",""+schema);
        library.set("pageSize",""+pageSize);library.set("cacheMiB",""+cacheMiB);
    }
    DriverConfigLoader loader() {
        return DriverConfigLoader.programmaticBuilder()
            .withDuration(CONNECTION_CONNECT_TIMEOUT,Duration.ofSeconds(connect))
            .withDuration(CONNECTION_INIT_QUERY_TIMEOUT,Duration.ofSeconds(connect))
            .withDuration(REQUEST_TIMEOUT,Duration.ofSeconds(request))
            .withDuration(METADATA_SCHEMA_REQUEST_TIMEOUT,Duration.ofSeconds(schema))
            .withInt(REQUEST_PAGE_SIZE,pageSize).build();
    }
}
