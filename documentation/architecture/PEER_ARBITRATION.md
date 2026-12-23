# Simultaneous connections (proposal for Phase 5, not implemented)

## Current limitation
If two phones scan and advertise at once, each opens a client link to the other. The app keeps both, runs the test twice and cannot tell that both lead to the same phone. Reconnect also takes the first PHANTOM peer found.

## Symmetric rule
1. Each app session picks a random 16-byte instance ID, new at every start, sent only after connecting (in HELLO, both directions). Nothing is added to the advertisement.
2. Two links with the same remote ID are duplicate candidates.
3. The link opened by the side with the **lower ID** survives. The side that opened the other link closes it. Equal IDs: both regenerate.
4. Both phones apply the same rule, so neither has a permanent role. The winner changes with each session.

## Safety
- Instance IDs are unauthenticated and can be copied. Before Phase 4, only mark duplicates. Close one only after both links have authenticated the same identity key; then compare identity public keys instead.
- Never close the only working link.
- After a loss, the previous initiator retries first; the other side retries after a 5 s plus random delay.

## To verify on phones
Android may carry both GATT roles over one radio link. Check that closing the losing client leaves the surviving direction working.

## Protocol impact
HELLO keeps its size, but its 16 bytes become stable for a session. This needs approval before Phase 5.
