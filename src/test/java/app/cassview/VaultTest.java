package app.cassview;

import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class VaultTest {
    private final String name = "Test-"+UUID.randomUUID();
    Profile account(String user) { return new Profile(name,"localhost",9042,"dc",user,true,"Testing"); }

    @Test void accountIsolation(@TempDir Path temp) throws Exception {
        Profile a=account("reader"), b=account("writer");
        assertNotEquals(Vault.target(a),Vault.target(b));
        assertNotEquals(Vault.target(a),Vault.target(new Profile(name,"other",9042,"dc","reader",true,"Testing")));
        assertNotEquals(Vault.target(a),Vault.target(new Profile(name,"localhost",9042,"dc","reader",false,"Testing")));
        try(var lib=new Library(temp)) {
            lib.remember(a);lib.remember(b);lib.remember(b);
            assertEquals(List.of(a,b),lib.accounts());
            lib.forget(a);
            assertEquals(List.of(b),lib.accounts());
        }
    }

    @Test @EnabledIfEnvironmentVariable(named="CASSVIEW_VAULT_TEST",matches="true")
    void roundTrip() {
        var a=account("test1"); var b=account("test2");
        List<Profile> created=new ArrayList<>();
        try {
            for(Profile p:List.of(a,b)) {
                Vault.save(p,"dummy-"+p.user());created.add(p);
            }
            Vault.save(a,"updated");
            assertTrue("updated".equals(Vault.read(a)));
            assertTrue("dummy-test2".equals(Vault.read(b)));
            Vault.forget(a);created.remove(a);
            assertThrows(IllegalStateException.class,()->Vault.read(a));
        } finally { created.forEach(Vault::forget); }
    }
}
