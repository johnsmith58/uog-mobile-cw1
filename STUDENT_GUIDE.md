# Event Manager: presentation guide

## How the project is organised

The app uses XML layouts for the appearance, Kotlin activities for screen behaviour,
and SQLite for storing events and sessions on the device.

| Screen or feature | XML file in `app/src/main/res` | Kotlin file in `app/src/main/java/com/example/eventmanager` |
| --- | --- | --- |
| Event list and search | `layout/activity_main.xml`, `layout/item_event.xml` | `MainActivity.kt`, `EventAdapter.kt` |
| Add or edit event | `layout/activity_add_event.xml` | `AddEventActivity.kt` |
| Event details and session list | `layout/activity_event_detail.xml`, `layout/item_session.xml` | `EventDetailActivity.kt` |
| Add or edit session | `layout/activity_add_session.xml` | `AddSessionActivity.kt` |
| Event detail menu | `menu/menu_event_detail.xml` | `EventDetailActivity.kt` |
| Database | — | `EventDatabase.kt` |
| Data models | — | `Event.kt`, `EventSession.kt` |
| Shared badge colours | `drawable/badge_background.xml` | `EventBadges.kt` |

`strings.xml` contains labels and messages. `styles.xml` contains reusable appearance
settings, such as input sizes and session action buttons.

## Explain one screen

1. `onCreate()` opens its XML layout using `setContentView()`.
2. `findViewById()` connects a Kotlin variable to a view's XML ID.
3. Click listeners respond when the user presses a button.
4. The activity validates input and calls `EventDatabase` to read or save data.
5. `onResume()` refreshes the detail/list screen when the user returns from a form.

The session list inflates `item_session.xml` once for each matching session.
Inflating means creating a view from an XML layout; Kotlin then fills it with values.

## Explain saving and relationships

- Required event fields and optional contact formats are validated before review.
- The confirmation dialog lets the user return to editing or confirm the save.
- Duplicate checking excludes the event's own ID when editing.
- A new event/session has ID 0 in Kotlin; SQLite generates its saved ID.
- Each session stores `event_id`, linking it to its parent event.
- Deleting an event sets `deleted_at` on the event and its active sessions in one transaction.
  Records remain in SQLite; lists, searches, counts, and duplicate checks exclude deleted rows.
- Events and sessions have UTC `created_at`, `updated_at`, and nullable `deleted_at`.
  Version 4 migrates existing records without data loss, using migration time for unknown timestamps.
- SQL selection arguments (`?`) keep user input separate from SQL instructions.
- A database transaction keeps the duplicate check and event save together.
- Database upgrades add new tables/columns while preserving existing event records.

## Suggested demonstration

Create an event, show a validation error, review its details, and confirm the save.
Open the event, add two sessions, edit one, and search by name or description.
Show the organiser/date event filters. Finally, delete the event and explain why its
sessions are soft-deleted automatically.

## Cloud upload

- `CloudApi.kt` sends HTTP requests with JSON using `HttpURLConnection`.
- `CloudSync.kt` builds an events-and-sessions JSON snapshot from SQLite and runs
  requests on one background worker. The UI stays responsive.
- `MainActivity.kt` handles the cloud button and displays connection/result messages.
- `CloudUploadViewModel.kt` holds the upload/loading state during screen rotation.
  The XML `ProgressBar` shows while uploading; the Upload button is disabled until it finishes.
- `network_security_config.xml` allows HTTP only for the local development server.

### PHP server address

The URL is configured in `res/values/strings.xml` as `cloud_api_base_url`.
For the standard Android emulator it is `http://10.0.2.2:3000`: this address reaches
`http://localhost:3000` on the computer. `localhost` inside Android means Android
itself, not the computer.

Keep the PHP/MySQL server running during the demonstration. The PHP scripts are in
`../php-api`. For a physical phone, use a reachable server address (for example the
computer's LAN address) and update the network-security domain if using local HTTP.
For an internet-hosted service, use its HTTPS URL; a localhost server is a local demo.

### Explain the upload flow

1. The user taps Upload and confirms uploading all events and sessions.
   The supplied `upload.php` replaces the server data with the phone's snapshot.
2. The app checks Android's validated internet connection.
3. It sends `POST /upload.php` with `{ "events": [...] }`. Each event contains a
   `sessions` array. Dates use the database format `YYYY-MM-DD`.
4. The app displays the upload result. Failed uploads never change local records;
   the user can tap Upload again to retry.

The mobile app only uploads data. It does not call GET/retrieve endpoints, download
server records, or automatically synchronise local changes. Later edits and deletes
reach the server the next time the user uploads the complete snapshot.

Upload snapshots include deleted records and all three timestamps. The separate PHP backend
must store these fields and filter `deleted_at` to preserve the same deletion history on the server.

Upload timestamps use UTC `YYYY-MM-DD HH:MM:SS` for MySQL DATETIME compatibility;
SQLite retains ISO timestamps and nullable deletion markers.

## Event cover and gallery photos

The event form groups required information in Event essentials and all optional fields in More details.
Users choose one cover and up to eight gallery photos using Photos or Android's Files picker; no URL field or
broad storage permission is needed. Selected JPEG, PNG, and WebP images are decoded off the main
thread, oriented and resized to 1280 pixels, and compressed to JPEG below 512 KiB each. App-owned
copies remain available if the original photo moves or its permission expires. Selections survive
rotation and are saved with the event; editing supports replacement and removal.

SQLite version 5 adds `cover_image` and JSON `gallery_images` filename fields without deleting
existing events. Cover photos appear in event cards and details; the detail page also shows the gallery.
Manual POST uploads include base64 JPEG content rather than phone paths. The adjacent PHP API
validates and saves the photo JSON in nullable events columns; `migration-photos.sql` upgrades an
existing MySQL database. Null cover and empty gallery explicitly remove server photos.

## Add to phone calendar

The event details page opens the phone calendar using `ACTION_INSERT` with the event name,
location, description, organiser, and optional contact details. Events become all-day entries
on their saved date. Insert-editor times run from local midnight through the last millisecond
of that same day, so the calendar editor does not display the following day as an inclusive end date.
The user reviews and saves the event in their calendar app. No calendar permission is needed.
If no calendar app handles insertion, the app displays a helpful message.
