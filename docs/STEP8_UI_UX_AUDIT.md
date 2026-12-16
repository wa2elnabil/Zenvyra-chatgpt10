# Stage 8 — UI/UX Audit

## Scope reviewed
- Home dashboard and connection-state messaging
- Country selection and Smart Connect explanation
- Server list grouping, sorting, filtering, and test actions
- Settings labels and advanced-options organization
- Theme selection and shared screen artwork usage

## Findings and changes

### 1. Non-manual server sorting was not global
**Finding:** Protocol, TCP-latency, and response-time modes still grouped profiles by subscription and sorted only inside each group. A fast server in a later subscription could therefore appear below a slower server in an earlier subscription.

**Change:** Manual mode retains subscription grouping and manual order. Country mode retains country grouping. Protocol, TCP-latency, and response-time modes now sort all filtered profiles together under one “All servers” group. The group subtitle explicitly says it is sorted across all subscriptions.

### 2. Empty-filter test actions could test unrelated servers
**Finding:** When filters produced no matches, the header test actions fell back to testing the complete profile list.

**Change:** TCP and response-time test actions now operate only on visible profiles and are disabled when the current filters produce no matches.

### 3. Home protection labels implied a broad security grade
**Finding:** “Strong / Moderate / Weak protection” could be read as an overall security guarantee, although the UI only derives the label from the app kill-switch setting and a basic transport-security classification.

**Change:** Replaced grades with mechanism-based labels:
- “Kill switch off”
- “Kill switch on”
- “Kill switch + encryption”

Supporting text now describes the selected transport and the consequence of having the kill switch disabled, without assigning an overall security grade.

### 4. Country selection explanation was redundant
**Finding:** The Country card repeated “Country or Random” without explaining persistence.

**Change:** It now says: “Choose a country or use Random. Your choice stays selected until you change it.”

## Reviewed but not changed
- Home connection state is derived from the VPN service's `ConnectionState`, rather than from the button animation.
- Smart Connect remains controlled by its explicit setting; the UI does not silently turn it on.
- Country changes during a connection/transition require confirmation.
- Server manual reordering remains available only in Manual mode with filters cleared.
- Settings are organized into connection, advanced connection, per-app, appearance, backup/help, and about sections.
- Theme selection exposes the seven existing theme modes. No new theme assets were invented or added.

## Validation
- Source archive integrity checked before editing.
- Static validation performed after editing: shell script syntax, XML parsing, workflow YAML parsing, and output ZIP integrity.
- Android compilation and JUnit execution were not performed: this environment has no configured Android SDK, no system Gradle installation, no cached Gradle distribution, and no Kotlin compiler. The Gradle wrapper distribution cannot be assumed available offline.
