package app.phantom.core;

import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;

/** Dependency-free tests. Vectors were produced by tools/protocol_reference.py. */
public final class CoreTests {
    static final String PACKET = "01010000000102030405060708090a0b0c0d0e0f000000006b49d200000000106465666768696a6b6c6d6e6f70717273";
    static final String FRAMES = "0100020100000004010100000001020304050607010002010001000408090a0b0c0d0e0f0000000001000201000200046b49d2000000001064656667010002010003000468696a6b6c6d6e6f70717273";
    static int passed;

    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        passed++;
        System.out.println("PASS " + name);
    }

    static boolean rejects(Runnable r) {
        try { r.run(); return false; } catch (IllegalArgumentException e) { return true; }
    }

    static byte[] patch(byte[] source, int at, int value) {
        byte[] copy = source.clone();
        copy[at] = (byte) value;
        return copy;
    }

    static final class Memory implements IdentityVault.Store {
        byte[] data;
        int writes;
        public byte[] read() { return data; }
        public void write(byte[] sealed) { data = sealed; writes++; }
    }

    /** Test-only JCE AES-GCM standing in for Android Keystore. */
    static IdentityVault.Wrapper aes(byte[] key) {
        return new IdentityVault.Wrapper() {
            byte[] run(int mode, byte[] iv, byte[] in) throws Exception {
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
                return c.doFinal(in);
            }
            public byte[] seal(byte[] plain) throws Exception {
                byte[] iv = new byte[12];
                new SecureRandom().nextBytes(iv);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                out.writeBytes(iv);
                out.writeBytes(run(Cipher.ENCRYPT_MODE, iv, plain));
                return out.toByteArray();
            }
            public byte[] open(byte[] sealed) throws Exception {
                return run(Cipher.DECRYPT_MODE, Arrays.copyOf(sealed, 12), Arrays.copyOfRange(sealed, 12, sealed.length));
            }
        };
    }

    static boolean fails(IdentityVault.Store store, IdentityVault.Wrapper wrapper) {
        try { IdentityVault.loadOrCreate(store, wrapper, new SecureRandom()); return false; }
        catch (Exception e) { return true; }
    }

    static void extra(byte[] packet, byte[] wire, Identity identity) {
        check(rejects(() -> Packet.decode(patch(wire, 31, 99))), "wrong length field rejected");
        check(rejects(() -> Packet.decode(patch(wire, 1, 9))), "unknown type rejected");
        check(rejects(() -> Packet.decode(patch(wire, 3, 1))), "nonzero flags rejected");
        check(rejects(() -> Packet.decode(new byte[Packet.MAX + 1])), "oversize packet rejected");
        byte[] frame = Fragments.split(packet, 1, 23).get(0);
        check(rejects(() -> new Fragments().add(patch(frame, 4, 255))), "index beyond count rejected");
        check(rejects(() -> new Fragments().add(patch(patch(frame, 6, 0), 7, 0))), "zero count rejected");
        check(rejects(() -> new Fragments().add(patch(frame, 6, 0x7f))), "huge count rejected");
        check(rejects(() -> new Fragments().add(new byte[8])), "empty fragment rejected");
        check(rejects(() -> new Fragments().add(new byte[513])), "oversize frame rejected");
        Fragments f = new Fragments();
        check(f.add(frame) == null && f.add(frame) == null, "identical duplicate tolerated");

        Reassembly r = new Reassembly();
        for (int i = 0; i < Reassembly.MAX_PEERS; i++) r.add("p" + i, frame, 0);
        check(rejects(() -> r.add("extra", frame, 1)), "incomplete transfers capped");
        r.add("extra", frame, Reassembly.TIMEOUT_MS);
        check(r.pending() == 1, "stale transfers expire");
        r.drop("extra");
        check(r.pending() == 0, "disconnect drops transfer");
        List<byte[]> whole = Fragments.split(wire, 2, 517);
        check(r.add("a", whole.get(0), 0) != null && r.add("a", whole.get(0), 1) != null, "peer reusable after completion");

        SendQueue q = new SendQueue();
        byte[] one = {1}, two = {2};
        q.offer(List.of(one, two));
        check(q.next() == one && q.next() == null, "one frame in flight");
        check(q.retry() == one, "retry keeps the frame");
        q.sent();
        check(q.next() == two, "order preserved");
        for (int i = 1; i < SendQueue.MAX_ATTEMPTS; i++) q.retry();
        check(q.retry() == null, "retries are limited");
        check(!q.offer(Collections.nCopies(SendQueue.MAX_FRAMES + 1, one)), "queue is bounded");

        try {
            byte[] key = new byte[32];
            Memory m = new Memory();
            Identity first = IdentityVault.loadOrCreate(m, aes(key), new SecureRandom());
            Identity second = IdentityVault.loadOrCreate(m, aes(key), new SecureRandom());
            check(first.fingerprint().equals(second.fingerprint()) && m.writes == 1, "identity persists across reload");
            byte[] good = m.data.clone();
            m.data = patch(good, 20, good[20] ^ 1);
            check(fails(m, aes(key)) && m.writes == 1, "corrupt identity not replaced");
            m.data = Arrays.copyOf(good, 5);
            check(fails(m, aes(key)) && m.writes == 1, "truncated identity not replaced");
            m.data = good;
            byte[] otherKey = new byte[32];
            otherKey[0] = 1;
            check(fails(m, aes(otherKey)) && m.writes == 1, "wrong wrapping key rejected");
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        check(rejects(() -> Identity.fromPrivateBytes(patch(identity.privateBytes(), 0, 2))), "unknown identity format rejected");
    }

    public static void main(String[] args) {
        byte[] id = new byte[16], nonce = new byte[16];
        for (int i = 0; i < 16; i++) { id[i] = (byte) i; nonce[i] = (byte) (100 + i); }
        byte[] wire = new Packet(Packet.HELLO, id, nonce, 0, 1800000000L).encode();
        check(HexFormat.of().formatHex(wire).equals(PACKET), "packet matches Python vector");
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        Fragments.split(wire, 513, 23).forEach(all::writeBytes);
        check(HexFormat.of().formatHex(all.toByteArray()).equals(FRAMES), "fragments match Python vector");

        byte[] big = new byte[5000];
        new SecureRandom().nextBytes(big);
        byte[] packet = new Packet(Packet.DATA, id, big, 0, 0).encode();
        for (int mtu : new int[] {23, 185, 517}) {
            List<byte[]> frames = new ArrayList<>(Fragments.split(packet, 9, mtu));
            Collections.reverse(frames);
            Fragments r = new Fragments();
            byte[] out = null;
            for (byte[] f : frames) out = r.add(f);
            check(Arrays.equals(Packet.decode(out).payload, big), "reassembly at MTU " + mtu);
        }
        check(rejects(() -> Packet.decode(Arrays.copyOf(wire, wire.length - 1))), "truncated packet rejected");
        byte[] wrong = wire.clone(); wrong[0] = 2;
        check(rejects(() -> Packet.decode(wrong)), "unknown version rejected");
        Fragments r = new Fragments();
        byte[] first = Fragments.split(packet, 1, 23).get(0);
        r.add(first);
        byte[] changed = first.clone(); changed[changed.length - 1] ^= 1;
        check(rejects(() -> r.add(changed)), "conflicting duplicate rejected");

        Identity a = Identity.generate(new SecureRandom()), b = Identity.generate(new SecureRandom());
        Identity again = Identity.fromPrivateBytes(a.privateBytes());
        check(again.fingerprint().equals(a.fingerprint()) && Arrays.equals(again.agreementPublic(), a.agreementPublic()),
                "identity survives serialization");
        check(Identity.verifyBinding(a.signingPublic(), a.agreementPublic(), a.binding()), "key binding verifies");
        check(!Identity.verifyBinding(a.signingPublic(), b.agreementPublic(), a.binding()), "swapped static key rejected");
        check(!a.fingerprint().equals(b.fingerprint()), "identities differ");
        extra(packet, wire, a);
        Locale before = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        check(LogLevel.of("LINK OK") == LogLevel.SUCCESS && LogLevel.of("SCANNING...") == LogLevel.INFO, "log levels ignore Turkish locale");
        Locale.setDefault(before);
        check(LogLevel.of("Timed out while scanning. Retry 1 in 1 s") == LogLevel.WARNING, "timeout is a warning");
        check(LogLevel.of("Disconnected (status 8). Retry 1 in 1 s") == LogLevel.INFO, "retry is info");
        check(LogLevel.of("Timed out. Gave up after 5 retries.") == LogLevel.ERROR, "giving up is an error");
        check(LogLevel.of("Stopped") == LogLevel.PLAIN, "other lines are plain");
        System.out.println(passed + " checks passed");
    }
}
