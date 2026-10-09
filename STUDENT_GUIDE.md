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
