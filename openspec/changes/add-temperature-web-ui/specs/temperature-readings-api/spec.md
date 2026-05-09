## ADDED Requirements

### Requirement: List distinct sensor names

The system SHALL expose `GET /api/sensors` returning the distinct sensor names present in the `temperature_reading` table as a JSON array of strings, sorted ascending.

#### Scenario: Sensors endpoint returns distinct names

- **WHEN** the `temperature_reading` table contains rows with `name` values `"sensor-b"`, `"sensor-a"`, `"sensor-a"`
- **AND** a client requests `GET /api/sensors`
- **THEN** the response status is `200 OK`
- **AND** the response `Content-Type` is `application/json`
- **AND** the response body is `["sensor-a","sensor-b"]`

#### Scenario: Sensors endpoint with no data

- **WHEN** the `temperature_reading` table is empty
- **AND** a client requests `GET /api/sensors`
- **THEN** the response status is `200 OK`
- **AND** the response body is `[]`

### Requirement: Query temperature readings filtered by sensor and time range

The system SHALL expose `GET /api/readings` that accepts a required `name` query parameter and optional ISO-local-datetime `from` and `to` query parameters, and returns the matching readings as JSON.

#### Scenario: Successful filtered query

- **WHEN** a client requests `GET /api/readings?name=sensor-a&from=2026-05-01T00:00:00&to=2026-05-02T00:00:00`
- **AND** the table contains rows for `sensor-a` whose `datetime` falls within `[from, to]`
- **THEN** the response status is `200 OK`
- **AND** the response `Content-Type` is `application/json`
- **AND** the response body has shape `{ "name": "sensor-a", "points": [ { "t": "<iso-datetime>", "v": <number> }, ... ], "truncated": false }`
- **AND** the `points` array is sorted by `t` ascending
- **AND** every returned reading has `name == "sensor-a"` and `datetime` in `[from, to]`

#### Scenario: Defaults applied when from/to are omitted

- **WHEN** a client requests `GET /api/readings?name=sensor-a` without `from` or `to`
- **THEN** the server treats the time range as the last 24 hours ending at the current server time
- **AND** the response is the same shape as the successful filtered query

#### Scenario: Missing required name parameter

- **WHEN** a client requests `GET /api/readings` with no `name` parameter
- **THEN** the response status is `400 Bad Request`

#### Scenario: Unknown sensor returns empty result

- **WHEN** a client requests `GET /api/readings?name=does-not-exist`
- **THEN** the response status is `200 OK`
- **AND** the response body is `{ "name": "does-not-exist", "points": [], "truncated": false }`

#### Scenario: Invalid datetime format

- **WHEN** a client requests `GET /api/readings?name=sensor-a&from=not-a-date`
- **THEN** the response status is `400 Bad Request`

#### Scenario: Truncation when result exceeds the cap

- **WHEN** the matching readings would exceed the server-side cap of 5000 points
- **THEN** the response `points` array contains at most 5000 entries (the most recent within range)
- **AND** the response body has `"truncated": true`

### Requirement: Read-only API contract

The endpoints under `/api/**` SHALL be read-only. The system SHALL NOT expose any HTTP method that writes, updates, or deletes temperature readings via this API.

#### Scenario: Write methods are not allowed

- **WHEN** a client sends `POST`, `PUT`, `PATCH`, or `DELETE` to `/api/readings` or `/api/sensors`
- **THEN** the response status is `405 Method Not Allowed` (or `404 Not Found` if no handler is mapped)
- **AND** no row in `temperature_reading` is created, modified, or removed
