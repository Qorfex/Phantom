# Security layers and group rules (design; only identity is implemented)

## How the layers fit
| Layer | Mechanism | When |
|---|---|---|
| Identity | Ed25519 key signs the X25519 static key | Phase 3 (foundation exists) |
| Authentication | Both identity keys and signatures sent in Noise XX payloads; checked against the verified contact | Phase 4 |
| Live session | Noise transport keys, new on every connection | Phase 4, 8 |
| Message encryption | Double Ratchet, initialised from signed prekeys exchanged inside an authenticated Noise session, using a library's key agreement | Phase 10 |
| Offline delivery | Queue or relay the ratchet ciphertext; Noise wraps only the current hop | Phase 10, 11 |

The MVP (Phase 8) uses Noise only, so it sends only while connected. Libraries: snow (no formal audit per upstream) through JNI is the one clear case for Rust; for the ratchet, compare libsignal (AGPL-3.0) and vodozemac.

## Groups: MLS with equal peers
- Any member may propose and commit. Changes are signed. Admin is a role several members can hold and grant, not a fixed device.
- Competing commits on the same epoch: discard any whose author is removed by another valid competing commit; then removals beat other changes; then the lowest SHA-256 of the commit wins.
- Members keep the parent epoch for up to 24 h to switch to the winner, and re-send messages from the losing branch.
- A member that learns of a winner later than that rejoins from a current member's group info.

Unavoidable limits: peers converge only after commits reach them; keeping old epoch state weakens forward secrecy for that window; hash tie-breaks can be ground by a malicious member. This needs a prototype and review in Phase 12.
