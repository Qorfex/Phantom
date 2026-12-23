# Architecture

## Layers
```mermaid
flowchart TB
  UI[Flutter UI] -->|Pigeon| APP[Kotlin / Swift services]
  APP -->|UniFFI| CORE[Rust core: identity, sessions, messaging, routing]
  CORE --> DB[(SQLCipher)]
  CORE --> KS[Keystore / Keychain key wrapping]
  APP --> TM[Transport manager]
  TM --> BLE[BLE]
  TM --> LAN[Local Wi-Fi, later]
```
The core only sees "a link that carries packets", so messaging does not depend on a transport.

## Peer communication
```mermaid
sequenceDiagram
  participant A as Phone A
  participant B as Phone B
  B->>B: advertise service UUID, open GATT server
  A->>B: scan, connect, request MTU, subscribe
  A->>B: HELLO (version, nonce)
  B->>A: HELLO (version, nonce)
  A->>B: Noise XX message 1
  B->>A: message 2 (B identity proof)
  A->>B: message 3 (A identity proof)
  Note over A,B: check against pinned contact key or show safety number
  A->>B: DATA (ciphertext)
  B->>A: DATA (encrypted delivery ack)
```

## Connection lifecycle
```mermaid
stateDiagram-v2
  [*] --> Discovered
  Discovered --> Connecting
  Connecting --> Handshaking: link ready
  Connecting --> Backoff: timeout 10 s
  Handshaking --> Secure: authenticated
  Handshaking --> Closed: verification failed
  Secure --> Backoff: link lost
  Backoff --> Connecting: retry 1, 2, 4 ... 60 s
  Secure --> Closed: block or user disconnect
  Closed --> [*]
```

## Cryptographic data flow
```mermaid
flowchart LR
  P[Plaintext] --> E[Noise transport encrypt] --> K[Packet] --> F[Fragments] --> R((Radio))
  R --> G[Reassemble] --> V[Parse and validate] --> D[Decrypt and authenticate] --> S[(Encrypted DB)]
```
A new handshake happens on every connection and after 1 hour or 1,000 messages. A changed identity key blocks sending until the user re-verifies.

## Database schema (SQLCipher)
```sql
CREATE TABLE identity(id INTEGER PRIMARY KEY CHECK(id=1), ed_public BLOB NOT NULL,
  wrapped_private BLOB NOT NULL, created_at INTEGER NOT NULL);
CREATE TABLE contacts(id INTEGER PRIMARY KEY, ed_public BLOB UNIQUE NOT NULL, nickname TEXT,
  verified INTEGER NOT NULL DEFAULT 0, blocked INTEGER NOT NULL DEFAULT 0);
CREATE TABLE conversations(id INTEGER PRIMARY KEY, contact_id INTEGER REFERENCES contacts(id) ON DELETE CASCADE,
  expiry_seconds INTEGER);
CREATE TABLE messages(message_id BLOB PRIMARY KEY, conversation_id INTEGER NOT NULL
  REFERENCES conversations(id) ON DELETE CASCADE, outgoing INTEGER NOT NULL, body BLOB NOT NULL,
  state TEXT NOT NULL CHECK(state IN('pending','sent','relayed','delivered','read','received')),
  created_at INTEGER NOT NULL, expires_at INTEGER);
CREATE TABLE outbox(message_id BLOB PRIMARY KEY REFERENCES messages(message_id) ON DELETE CASCADE,
  attempts INTEGER NOT NULL DEFAULT 0, next_retry INTEGER NOT NULL);
CREATE TABLE attachments(id INTEGER PRIMARY KEY, message_id BLOB REFERENCES messages(message_id) ON DELETE CASCADE,
  path TEXT NOT NULL, size INTEGER NOT NULL, sha256 BLOB NOT NULL);
CREATE TABLE relay_packets(message_id BLOB PRIMARY KEY, packet BLOB NOT NULL, expires_at INTEGER NOT NULL);
CREATE TABLE settings(key TEXT PRIMARY KEY, value TEXT NOT NULL);
```
