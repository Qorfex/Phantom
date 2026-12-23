# Threat model
Assets: message content, identity keys, contact graph, user presence.

| Threat | Mitigation | Remaining risk |
|---|---|---|
| Sniffing / interception | Noise encryption | Timing, sizes and PHANTOM's presence visible |
| Modification | AEAD | Attacker can still drop traffic |
| Replay | Noise nonces, message-id cache | Cache is bounded |
| Impersonation / MITM | Signed static key, QR and safety number | Unverified first contact is exposed |
| Malicious relay (Phase 11) | End-to-end ciphertext, TTL, quotas | Can delay, drop, observe metadata |
| Flooding / malformed input | Strict parser, size and rate limits | Jamming and DoS remain |
| Database theft | SQLCipher, hardware-wrapped key | Unlocked or compromised phone |
| Unauthorized group member | MLS, admin commits | Malicious admin or member |
| Bluetooth tracking | No stable ID in adverts, OS address rotation | Radio fingerprinting |

Not protected: compromised phone or OS, physical access to an unlocked phone, screenshots, observation, traffic analysis, jamming. PHANTOM does not offer perfect anonymity. No independent security review has been done, so it must not be called production-secure.
