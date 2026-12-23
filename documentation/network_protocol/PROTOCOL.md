# Wire protocol v1 (draft; frozen after Phase 6 device tests)
All integers are big-endian.

## GATT
Service `7f2a0001-9c4b-4f6e-a1d3-5048414e544d`
- `7f2a0002-…` RX: client writes (with response)
- `7f2a0003-…` TX: server notifies
The advertisement carries the service UUID only.

## Packet (32-byte header)
| Offset | Size | Field |
|---|---|---|
| 0 | 1 | version = 1 |
| 1 | 1 | type: 1 HELLO, 2 HANDSHAKE, 3 DATA |
| 2 | 1 | ttl (0 for direct) |
| 3 | 1 | flags, must be 0 |
| 4 | 16 | random message id |
| 20 | 8 | expiry, Unix seconds (0 = none) |
| 28 | 4 | payload length |

Maximum packet: 16,384 bytes. HELLO payload is a 16-byte nonce. Delivery acks travel encrypted inside DATA. Direct DATA is authenticated by the Noise session; header fields are not, so receivers must not trust them for security decisions until Phase 11 defines an authenticated envelope.

## Fragment (8-byte header)
version(1) = 1, reserved(1) = 0, transfer id(2), index(2), count(2), data.
Frame size = min(MTU - 3, 512).

## Receiver rules
Drop on unknown version or type, nonzero flags/reserved, length mismatch, index ≥ count, changed count, conflicting duplicate, or size over the limit. Frames over 512 bytes and counts over 1,366 are rejected. At most 4 peers may have an incomplete transfer; one expires after 30 s (checked when the next frame arrives). The Python tool does not cover those two limits.

## Phase 2 test exchange (temporary, remove in Phase 4)
After HELLO both ways, the client sends one DATA packet with 2,000 random bytes and the server returns it unchanged. This DATA is NOT encrypted or authenticated. It carries no user content and is refused unless the app is a debuggable build.
