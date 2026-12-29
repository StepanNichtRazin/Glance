# Publish metrics over one SSH connection

A systemd user timer sends a [JSON sample](../../docs/metrics.md) about every 40 seconds. A separate service owns the OpenSSH connection so it survives the end of each publish job. The receiver runs once per sample on a new channel. Server logs can still show those sessions even when there is only one TCP connection and one authentication.

## Requirements

- Linux with systemd user services, Bash, Python 3 and OpenSSH.
- An existing `~/.local/lib/glance/collector.py` that prints one sample and exits.
- A dedicated key at `~/.local/lib/glance/publisher` with mode 0600. On the receiver, restrict the key to a command that reads one sample from standard input and exits successfully after accepting it. Disable forwarding and interactive access for this key.
- A verified server host key in `~/.ssh/glance_known_hosts`. Use a separate account on the sender if other processes running as your user must not have access to the shared connection.

## Install

Run these commands from this directory as the collector user. Back up any existing publisher and units first. Edit the installed SSH configuration to set the receiver host, user and paths before starting the timer.

```sh
lib="$HOME/.local/lib/glance"
units="$HOME/.config/systemd/user"
install -d -m 700 "$lib"
mkdir -p "$units"
install -m 600 ssh_config.example "$lib/ssh_config"
"${EDITOR:-vi}" "$lib/ssh_config"
systemctl --user stop glance-publish.timer 2>/dev/null || true
install -m 700 publish "$lib/publish"
install -m 644 glance-ssh.service glance-publish.service glance-publish.timer "$units/"
systemctl --user daemon-reload
systemctl --user enable --now glance-publish.timer
```

Only the timer needs enabling. Stopping it also stops the connection. Restart the timer after changing the SSH configuration.

## Verify

```sh
systemctl --user list-timers glance-publish.timer
journalctl --user -u glance-publish.service -u glance-ssh.service --since '3 minutes ago'
ssh -F /dev/null -S "$XDG_RUNTIME_DIR/glance-publisher/master" -O check glance-ingest
```

Check that the master PID stays the same across several successful samples and that `sampledAtEpochMs` advances at the receiver. If the socket is missing, the publisher waits up to five seconds and fails that sample. A stale socket cannot trigger a direct login. Only the master reconnects, waiting two minutes after it exits. Missed samples are not queued.
