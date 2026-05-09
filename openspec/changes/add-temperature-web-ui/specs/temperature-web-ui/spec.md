## ADDED Requirements

### Requirement: Serve the temperature browser page

The system SHALL serve an HTML page at `GET /` rendered with Thymeleaf that lets a user filter temperature readings by sensor name and time range and view them as a line chart on a `<canvas>` element.

#### Scenario: Page loads with sensor list populated from the database

- **WHEN** a user requests `GET /` with at least one distinct sensor name present in the `temperature_reading` table
- **THEN** the response status is `200 OK`
- **AND** the response `Content-Type` is `text/html`
- **AND** the rendered HTML contains a `<select>` element whose `<option>` values are exactly the distinct sensor names returned by the repository, in alphabetical order

#### Scenario: Page loads when no sensor data exists

- **WHEN** a user requests `GET /` and the `temperature_reading` table is empty
- **THEN** the response status is `200 OK`
- **AND** the rendered HTML contains the filter form with an empty (or single placeholder option) sensor `<select>`
- **AND** the page does not error

### Requirement: Filter form for sensor and time range

The page SHALL present a filter form with a sensor dropdown, a "from" datetime input, a "to" datetime input, and a submit control, and SHALL default the time range client-side to the last 24 hours.

#### Scenario: Default time range is last 24 hours

- **WHEN** the page first loads in a browser
- **THEN** the "to" input is initialized to the current local time
- **AND** the "from" input is initialized to 24 hours before the "to" value

#### Scenario: User submits the filter

- **WHEN** the user selects a sensor, picks a "from" and "to" datetime, and submits the form
- **THEN** the page issues a `GET /api/readings?name=<sensor>&from=<from>&to=<to>` request via `fetch()`
- **AND** the page does not perform a full-page reload

### Requirement: Render temperature readings as a Chart.js line chart

The page SHALL render the readings returned by `/api/readings` as a line chart on a `<canvas>` element using the Chart.js library, with the X axis showing the reading datetime and the Y axis showing the temperature value.

#### Scenario: Chart is drawn after a successful filter

- **WHEN** `/api/readings` returns a non-empty `points` array
- **THEN** a Chart.js line chart is drawn on the canvas
- **AND** the X axis labels are the `t` (datetime) values in ascending order
- **AND** the Y axis values are the `v` (temperature) values
- **AND** the chart's dataset label is the selected sensor name

#### Scenario: Chart is redrawn on subsequent filter submissions

- **WHEN** the user submits the filter form a second time with different parameters
- **THEN** the previous chart is replaced (destroyed/updated) so that only the latest data is shown on the canvas

#### Scenario: Empty result is handled gracefully

- **WHEN** `/api/readings` returns an empty `points` array
- **THEN** the chart area shows a "no data" indication (empty chart or message) and does not throw a JavaScript error

#### Scenario: Truncation is communicated to the user

- **WHEN** `/api/readings` returns `"truncated": true`
- **THEN** the page surfaces a visible notice that the displayed data has been truncated

### Requirement: Static assets and Chart.js delivery

The system SHALL deliver Chart.js to the browser via a `<script>` tag (CDN or bundled static asset) and SHALL serve the page-specific JavaScript and CSS from `src/main/resources/static/`.

#### Scenario: Chart.js is referenced by the page

- **WHEN** a user loads `GET /`
- **THEN** the rendered HTML contains a `<script>` element that loads Chart.js (e.g., `chart.umd.min.js`) at a pinned version
