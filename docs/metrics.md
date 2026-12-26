# Metrics integration

An adapter can translate an existing collector's output to a small JSON document. The application requests the exact URL saved in the profile. A TCP probe and an HTTPS request may have different destinations, so a good TCP result says nothing about the identity or freshness of the metrics source.

## Request

```http
GET /v1/metrics HTTP/1.1
Host: metrics.example.org
Accept: application/json
```

Use a trusted HTTPS certificate valid for the configured hostname. The client follows no redirects. Credentials, query strings and fragments are rejected. Paths are saved as plain text in private preferences, so they must not contain secrets. The app supplies no authentication headers. Keep private telemetry inside an appropriately restricted network.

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
| temperatureC | number | Celsius, in the range −273.15 to 1,000 |

Supply at least one measurement. Unavailable measurements can be omitted or set to null. Unknown fields are ignored. Duplicate top-level keys, strings in place of numbers, and timestamps more than five minutes ahead of the device clock invalidate the response. A sample older than five minutes is marked stale even if the request succeeded.

## Extend the app

Implement a transport behind `DeviceMonitor` in a data module and pass it to `DashboardModel` at the composition root. Keep Android types out of `core`. A monitor should return failed results for transport errors, propagate coroutine cancellation, bound response sizes and network timeouts, and never write raw response bodies or credentials to logs. Extend the validation and decoder tests before adding fields. A new endpoint adapter can use the current schema without changing the app.
