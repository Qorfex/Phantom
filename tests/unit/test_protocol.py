import os, sys, unittest
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "..", "tools"))
import protocol_reference as p

class ProtocolTests(unittest.TestCase):
    def test_roundtrip_all_mtus(self):
        packet = p.encode(3, bytes(16), os.urandom(4000))
        for mtu in (23, 185, 247, 517):
            r, out = p.Reassembler(), None
            frames = p.fragment(packet, 7, mtu)
            for f in reversed(frames):
                self.assertLessEqual(len(f), min(mtu - 3, 512))
                out = r.add(f) or out
            self.assertEqual(out, packet)
            self.assertEqual(p.decode(out)[0], 3)

    def test_rejects_bad_input(self):
        good = p.encode(3, bytes(16), b"x")
        for bad in (good[:-1], b"\x02" + good[1:], good + b"x", b""):
            with self.assertRaises(ValueError):
                p.decode(bad)
        with self.assertRaises(ValueError):
            p.encode(3, bytes(16), bytes(p.MAX_PACKET))

    def test_rejects_conflicting_duplicate(self):
        r = p.Reassembler()
        first = p.fragment(p.encode(3, bytes(16), bytes(100)), 1, 23)[0]
        r.add(first)
        self.assertIsNone(r.add(first))
        with self.assertRaises(ValueError):
            r.add(first[:-1] + b"\xff")

if __name__ == "__main__":
    unittest.main()
