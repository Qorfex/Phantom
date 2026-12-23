package app.phantom.core;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Arrays;
import org.bouncycastle.crypto.params.*;
import org.bouncycastle.crypto.signers.Ed25519Signer;

/** Ed25519 identity key that signs an X25519 static key. */
public final class Identity {
    private static final byte[] CONTEXT = "PHANTOM-v1-static".getBytes(StandardCharsets.US_ASCII);
    private final Ed25519PrivateKeyParameters signing;
    private final X25519PrivateKeyParameters agreement;

    private Identity(Ed25519PrivateKeyParameters s, X25519PrivateKeyParameters a) { signing = s; agreement = a; }

    public static Identity generate(SecureRandom random) {
        return new Identity(new Ed25519PrivateKeyParameters(random), new X25519PrivateKeyParameters(random));
    }

    /** SECRET: only store this encrypted. */
    public byte[] privateBytes() {
        byte[] out = new byte[65];
        out[0] = 1;
        System.arraycopy(signing.getEncoded(), 0, out, 1, 32);
        System.arraycopy(agreement.getEncoded(), 0, out, 33, 32);
        return out;
    }

    public static Identity fromPrivateBytes(byte[] in) {
        if (in.length != 65 || in[0] != 1) throw new IllegalArgumentException("unknown identity format");
        return new Identity(new Ed25519PrivateKeyParameters(Arrays.copyOfRange(in, 1, 33), 0),
                new X25519PrivateKeyParameters(Arrays.copyOfRange(in, 33, 65), 0));
    }

    public byte[] signingPublic() { return signing.generatePublicKey().getEncoded(); }
    public byte[] agreementPublic() { return agreement.generatePublicKey().getEncoded(); }

    public byte[] binding() {
        Ed25519Signer s = new Ed25519Signer();
        s.init(true, signing);
        s.update(CONTEXT, 0, CONTEXT.length);
        s.update(agreementPublic(), 0, 32);
        return s.generateSignature();
    }

    public static boolean verifyBinding(byte[] signingPublic, byte[] agreementPublic, byte[] signature) {
        if (signingPublic.length != 32 || agreementPublic.length != 32 || signature.length != 64) return false;
        try {
            Ed25519Signer s = new Ed25519Signer();
            s.init(false, new Ed25519PublicKeyParameters(signingPublic, 0));
            s.update(CONTEXT, 0, CONTEXT.length);
            s.update(agreementPublic, 0, 32);
            return s.verifySignature(signature);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public String fingerprint() {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(signingPublic());
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < 16; i++) {
                if (i > 0 && i % 2 == 0) out.append(' ');
                out.append(String.format("%02X", h[i] & 0xff));
            }
            return out.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
