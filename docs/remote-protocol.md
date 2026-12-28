# Glance Remote protocol

The dashboard listens on its active VPN IPv4 address in `100.64.0.0/10`, TCP port 41473. Clients use TLS 1.2 or newer. Each connection carries one request and one response. No command accepts a URL, shell command, destination address or file path.

## Establish trust

Before sending a pairing code, compare the first 24 hexadecimal characters of the SHA-256 digest of the DER leaf certificate with the value displayed locally on the dashboard. Ignore display spaces and letter case. After pairing, store the complete digest and verify it before sending any subsequent request. Reject mismatches and timeouts. Never send credentials in early data.

The dashboard issues two independent 32-byte random tokens. The client keeps the tokens and pinned fingerprint in protected storage. The dashboard saves token hashes and binds the grant to the observed client IPv4 address. The two tokens authorize separate sets of commands. The dashboard also enforces local consent on each request. Metrics credentials do not authorize any commands.

## Request

Send an uppercase ASCII verb, one space, a credential and one LF byte. The line before LF is at most 70 bytes. The pairing code contains eight ASCII decimal digits, including any leading zeroes. Each token contains 64 lowercase hexadecimal characters. There is no request body.

| Verb | Credential | Successful payload |
| --- | --- | --- |
| `PAIR` | One-time code | Wake token, one space, camera token, 129 ASCII bytes total |
| `WAKE` | Wake token | Empty after transmission of the local wake packets |
| `PROBE` | Wake token | ASCII `UP` or `DOWN` for the selected TCP service |
| `FRONT` | Camera token | One JPEG from the front camera |
| `BACK` | Camera token | One JPEG from the rear camera |
| `STOP` | Camera token | Empty after stopping the current preview |

## Response

A successful response starts with `OK`, one space, the decimal byte count and LF. Read exactly that many bytes. The maximum is 1,048,576 bytes. An empty payload has length zero. Reject a truncated response and unexpected payloads. Treat frames and pairing data as sensitive. Do not log them.

Errors contain `ERR`, one space, one code and LF without a body.

| Code | Client action |
| --- | --- |
| `AUTH` | Check the pairing code, peer address or saved grant. Do not retry credentials automatically. |
| `DISABLED` | Ask the operator to check access on the dashboard. |
| `BUSY` | Wait for the current operation to finish. |
| `CAMERA` | Check camera availability and local permissions. |
| `NETWORK` | Check the local link and reselect the server. |
| `RATE` | Back off before trying again. |
| `REQUEST` | Check framing, verb and credential format. |

Allow at most one frame request in flight. Stop on disconnect, loss of foreground visibility or a five-minute session limit. Send `STOP` when possible. The dashboard releases an idle camera after five seconds. Follow the [access guide](remote.md) for local authorization, limits and recovery.
