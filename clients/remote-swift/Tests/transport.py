"""Loopback-only mock. Creates and removes a one-time TLS certificate."""
import hashlib
from pathlib import Path
import socket
import ssl
import subprocess as sp
from tempfile import TemporaryDirectory

ROOT = Path(__file__).resolve().parents[1]
WAKE, CAMERA = b"a" * 64, b"b" * 64


def ok(body=b""):
    return b"OK %d\n" % len(body) + body


def run(tmp):
    sp.run(["xcrun", "swiftc", "-swift-version", "5", "-O", "-DGLANCE_TRANSPORT_TESTS",
            str(ROOT / "Sources/Transport.swift"), str(ROOT / "Tests/TransportTests.swift"),
            "-o", str(tmp / "client")], check=True)
    sp.run(["openssl", "req", "-new", "-x509", "-nodes", "-newkey", "ec",
            "-pkeyopt", "ec_paramgen_curve:prime256v1",
            "-days", "1", "-subj", "/CN=localhost", "-keyout", "key.pem", "-out", "cert.pem"],
           check=True, cwd=tmp, stderr=sp.DEVNULL)
    ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    ctx.load_cert_chain(tmp / "cert.pem", tmp / "key.pem")
    der = ssl.PEM_cert_to_DER_cert((tmp / "cert.pem").read_text())
    fingerprint = hashlib.sha256(der).hexdigest()
    commands = [
        (None, None),
        (b"PAIR 01234567", ok(WAKE + b" " + CAMERA)),
        (None, None),
        (b"WAKE " + WAKE, ok()),
        (b"PROBE " + WAKE, ok(b"UP")),
        (b"FRONT " + CAMERA, ok(b"\xff\xd8" + bytes(1048572) + b"\xff\xd9")),
        (b"BACK " + CAMERA, b"ERR DISABLED\n"),
        (b"STOP " + CAMERA, ok()),
        (b"BACK " + CAMERA, b"OK 1048577\n"),
        (b"PROBE " + WAKE, ok(b"BAD")),
        (b"PROBE " + WAKE, None),
    ]
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", 0))
        listener.settimeout(10)
        listener.listen()
        client = sp.Popen([str(tmp / "client"), str(listener.getsockname()[1]), fingerprint], cwd=tmp)
        try:
            for expected, reply in commands:
                conn, _ = listener.accept()
                conn.settimeout(4)
                if expected is None:
                    try:
                        with ctx.wrap_socket(conn, server_side=True) as channel:
                            assert not channel.recv(1), "Sent data to unverified peer"
                    except (ssl.SSLError, ConnectionResetError):
                        pass
                    continue
                with ctx.wrap_socket(conn, server_side=True) as channel:
                    assert channel.recv(256) == expected + b"\n"
                    if reply:
                        channel.sendall(reply[:2])
                        channel.sendall(reply[2:])
                    else:
                        assert not channel.recv(1)
            assert client.wait(timeout=10) == 0
        finally:
            if client.poll() is None:
                client.kill()
                client.wait()


if __name__ == "__main__":
    with TemporaryDirectory() as path:
        run(Path(path))
