package app.cassview;

import com.github.javakeyring.Keyring;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.HexFormat;

final class Vault {
    private Vault() {}

    // Use a separate target even on providers that index by service alone.
    static String target(Profile profile) {
        try {
            var hash = MessageDigest.getInstance("SHA-256");
            for (String value : new String[]{profile.name(),profile.hosts(),Integer.toString(profile.port()),
                    profile.dc(),Boolean.toString(profile.tls()),profile.environment(),profile.user()}) {
                hash.update((value.length()+":"+value).getBytes(StandardCharsets.UTF_8));
            }
            return "CassView-"+HexFormat.of().formatHex(hash.digest());
        } catch(NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    static String read(Profile profile) {
        try(var store=Keyring.create()) {
            String secret=store.getPassword(target(profile),profile.user());
            if(secret==null || secret.isEmpty()) throw new IllegalStateException();
            return secret;
        } catch(Exception | LinkageError e) {
            throw new IllegalStateException("Password unavailable. Unlock the OS credential store or enter a password manually.");
        }
    }

    static void save(Profile profile,String password) {
        if(profile.user().isBlank() || password.isEmpty()) throw new IllegalArgumentException("Enter a username and password.");
        try(var store=Keyring.create()) {
            store.setPassword(target(profile),profile.user(),password);
        } catch(Exception | LinkageError e) {
            throw new IllegalStateException("Could not save the password. Check the OS credential store.");
        }
    }

    static void forget(Profile profile) {
        try(var store=Keyring.create()) {
            store.deletePassword(target(profile),profile.user());
        } catch(Exception | LinkageError e) {
            throw new IllegalStateException("Could not remove the password. Check the OS credential store.");
        }
    }

    record Account(Profile profile) {
        public String toString() { return profile.name()+"   ·   "+profile.user()+" @ "+profile.hosts()+":"+profile.port()+"   ·   "+profile.environment()+(profile.tls()?"   TLS":""); }
    }
}
