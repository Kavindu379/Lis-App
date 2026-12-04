# Patient Android app

This Android project is independent of the web project. The app starts without a server and offers a separate sample-data demo. Demo changes exist only while the demo is open and are not sent to the laboratory.

## Configure the hosted API

When the HTTPS API URL is available, provide `LIS_API_BASE_URL` as a Gradle property, including the `/api` suffix and excluding a trailing slash, for example in your user Gradle properties or with `-PLIS_API_BASE_URL=https://example.org/api`. Rebuild and reinstall the app. This URL is included in the APK and is not a secret. Never put database passwords, signing keys, or JWT secrets in the app.

The app keeps the bearer token only in memory; closing the process requires signing in again. No real API or device integration test has been performed yet. Check all endpoints against the deployed backend before release, especially time zones, error responses, and cancellation.

## Backend issue to resolve before using real patient data

In the existing backend source, `GET /api/results/appointment/:appointmentId` authenticates the caller but the controller query does not check whether the requested appointment belongs to that patient. The server must enforce ownership (and appropriate staff roles) before production use. The client cannot protect another patient's records. Review the report verification endpoint's data exposure as well.

The existing profile update endpoint ignores empty fields, so users cannot clear existing values through it. This needs a server contract change if clearing values is required. A failed appointment request may have reached the server, so refresh the appointment list before retrying to avoid duplicates.
