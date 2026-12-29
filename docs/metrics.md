# Metrics integration

An adapter can translate an existing collector's output to a small JSON document. The application requests the exact URL saved in the profile. A TCP probe and an HTTPS request may have different destinations, so a good TCP result says nothing about the identity or freshness of the metrics source.

## Request

```http
GET /v1/metrics HTTP/1.1
Host: metrics.example.org
Accept: application/json
```

Use a trusted HTTPS certificate valid for the configured hostname. The client follows no redirects. Embedded URL credentials, query strings and fragments are rejected. Paths are saved as plain text in private preferences, so they must not contain secrets.
For protected endpoints, set a read-only login in the profile. Glance sends an HTTP Basic authorization header over HTTPS using UTF-8. Leave both fields blank for an endpoint that does not need authentication. A 401 response prompts the user to check the login. A 403 indicates that the network or account lacks access.

Glance encrypts the login with AES-GCM using a key in Android Keystore and binds it to the profile ID and exact metrics URL. Changing or removing that URL clears the saved login. Use dedicated credentials and restrict access to trusted networks.

## Response

Return HTTP 200 with a UTF-8 JSON object, at most 65,536 bytes after decompression. Replace the illustrative timestamp with the actual sample time.

```json
{
  "sampledAtEpochMs": 1767225600000,
  "cpuPercent": 12.8,
  "memoryPercent": 43.5,
  "temperatureC": 41.0
}
```

| Field | Type | Meaning |
| --- | --- | --- |
| sampledAtEpochMs | positive integer | Capture time in Unix milliseconds, required |
| cpuPercent | number | Aggregate CPU utilization from 0 to 100 |
| memoryPercent | number | Used physical memory from 0 to 100 |
| temperatureC | number | CPU temperature in Celsius, from −273.15 to 1,000 |
| gpuTemperatureC, nvme0TemperatureC, nvme1TemperatureC | number | GPU and drive temperatures in the same range |
| diskPercent, swapPercent, batteryPercent | number | Disk usage, swap usage and battery charge, each from 0 to 100 |
| rxBytesPerSec, txBytesPerSec | number | Nonnegative receive and transmit rates in bytes per second |
| load1 | number | Nonnegative one-minute load average |
| uptimeSeconds | number | Seconds since boot, zero or greater |

Supply at least one measurement. Unavailable measurements can be omitted or set to null. Unknown fields are ignored. Duplicate top-level keys, strings in place of numbers, and timestamps more than five minutes ahead of the device clock invalidate the response. A sample older than five minutes is marked stale even if the request succeeded.

## Extend the app

Implement a transport behind `DeviceMonitor` in a data module and pass it to `DashboardModel` at the composition root. Keep Android types out of `core`. A monitor should return failed results for transport errors, propagate coroutine cancellation, bound response sizes and network timeouts, and never write raw response bodies or credentials to logs. Extend the validation and decoder tests before adding fields. A new endpoint adapter can use the current schema without changing the app.

## Publishing from Linux

The [SSH publisher](../tools/ssh-publisher/) sends samples from an existing Linux collector to an SSH receiver. It reuses one authenticated connection across timer runs. The dashboard still reads metrics over HTTPS.
