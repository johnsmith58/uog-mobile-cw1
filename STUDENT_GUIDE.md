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
- The foreign key uses `ON DELETE CASCADE`, so deleting an event deletes its sessions.
- SQL selection arguments (`?`) keep user input separate from SQL instructions.
- A database transaction keeps the duplicate check and event save together.
- Database upgrades add new tables/columns while preserving existing event records.

## Suggested demonstration

Create an event, show a validation error, review its details, and confirm the save.
Open the event, add two sessions, edit one, and search by name or description.
Show the organiser/date event filters. Finally, delete the event and explain why its
sessions are removed automatically.

## Cloud upload and automatic synchronisation

- `CloudApi.kt` sends HTTP requests with JSON using `HttpURLConnection`.
- `CloudSync.kt` builds an events-and-sessions JSON snapshot from SQLite and runs
  requests on one background worker. The UI stays responsive.
- `MainActivity.kt` handles the cloud button and displays connection/result messages.
- `CloudUploadViewModel.kt` holds the upload/loading state during screen rotation.
  The XML `ProgressBar` shows while uploading; the Sync button is disabled until it finishes.
- `EventDatabase.kt` asks for automatic sync after successful local saves/deletes.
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

### Explain the sync flow

1. The user taps the cloud icon and confirms uploading all events and sessions.
   The supplied `upload.php` replaces the server data with the phone's snapshot.
2. The app checks Android's validated internet connection and makes a read-only
   request to `retrieve.php` to verify the PHP service is reachable.
3. It sends `POST /upload.php` with `{ "events": [...] }`. Each event contains a
   `sessions` array. Dates use the database format `YYYY-MM-DD`.
4. Only after a successful response, it remembers that JSON snapshot locally and
   enables automatic sync. PHP preserves mobile IDs, so separate ID mapping is unnecessary.
5. Later edits (including session changes) send `PUT /update.php?id=<mobile ID>`.
   Deleted events send `DELETE /delete.php?id=<mobile ID>`.
6. New events use bulk upload because this API does not have a single-event insert.
7. Failed uploads never change local records or the last successful snapshot.
   Pending changes retry on later edits, when connectivity returns while the app is
   running, or when the main screen resumes. No background work is promised after
   Android stops the app; reopening it retries pending work.

This is one-way synchronisation from the phone to the server. It does not download
remote edits or merge changes from several phones. The bulk endpoint is intended
for this assignment's single-device database.
