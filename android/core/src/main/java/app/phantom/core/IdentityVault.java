package app.phantom.core;

import java.security.SecureRandom;
import java.util.Arrays;

/** Load-or-create logic. A stored identity that cannot be read is never replaced. */
public final class IdentityVault {
    public interface Store {
        /** Null only if nothing has ever been stored. */
        byte[] read() throws Exception;
        void write(byte[] sealed) throws Exception;
    }
    public interface Wrapper {
        byte[] seal(byte[] plain) throws Exception;
        byte[] open(byte[] sealed) throws Exception;
    }

    public static Identity loadOrCreate(Store store, Wrapper wrapper, SecureRandom random) throws Exception {
        byte[] sealed = store.read();
        Identity identity = sealed == null ? Identity.generate(random) : null;
        byte[] plain = identity == null ? wrapper.open(sealed) : identity.privateBytes();
        try {
            if (identity == null) return Identity.fromPrivateBytes(plain);
            store.write(wrapper.seal(plain));
            return identity;
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }
}
