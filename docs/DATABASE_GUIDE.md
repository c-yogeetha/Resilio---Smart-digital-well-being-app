# Resilio — Local SQLite Database Guide

This guide describes the schema created by the current Android source and gives read-only queries for inspection. The authoritative schema is in `app/src/main/java/com/team/wellbeing/data/ResilioDatabase.kt`.

## 1. Database location and version

- Database file: `resilio_local.db`
- SQLite helper: `ResilioDatabase : SQLiteOpenHelper`
- Current schema version: **11** (`DATABASE_VERSION`)
- Android application ID: `com.team.wellbeing`
- App-private path (device): `/data/user/0/com.team.wellbeing/databases/resilio_local.db`
- Equivalent path on many Android builds: `/data/data/com.team.wellbeing/databases/resilio_local.db`

The database is in the application's private sandbox. It is not a shared storage file and normally cannot be opened by an ordinary file manager. The source creates/upgrades it in `ResilioDatabase.onCreate()` and `onUpgrade()`.

## 2. How to inspect it in Android Studio

1. Connect the phone with USB debugging enabled and run the **debug** build of Resilio.
2. Open **View → Tool Windows → App Inspection**.
3. Select **Database Inspector**.
4. Select the running process `com.team.wellbeing`.
5. Expand `resilio_local.db` to inspect tables and execute SQL.

Database Inspector requires a debuggable app process. The app must have created/opened the database before it appears.

### Optional: copy the debug database to your computer

From the repository root, while the app is installed and the connected device is running the debug build:

```bash
adb exec-out run-as com.team.wellbeing cat databases/resilio_local.db > resilio_local.db
sqlite3 resilio_local.db
```

`run-as` is intended for debuggable builds. The resulting local copy contains private wellbeing information; keep it private and delete it when no longer needed.

Useful SQLite shell commands:

```sql
.tables
.schema
PRAGMA user_version;
PRAGMA table_info(daily_check_ins);
```

## 3. Current schema (version 11)

The following is the current table/column contract declared by `ResilioDatabase.kt`. `INTEGER` values used as booleans are stored as `0` or `1`. Timestamp columns ending in `_millis` are Unix epoch milliseconds. `date_key` is a local calendar date formatted `YYYY-MM-DD`.

### `daily_check_ins`

| Column | SQLite type | Null? | Meaning |
|---|---|---:|---|
| `date_key` | TEXT | No | Primary key; local date |
| `stress_level` | INTEGER | No | User-reported stress score (1–10) |
| `sleep_minutes` | INTEGER | No | User-reported sleep duration in minutes |
| `sleep_quality` | INTEGER | No | User-reported sleep quality (1–5) |
| `updated_at_millis` | INTEGER | No | Last check-in update time |
| `late_night_phone_minutes` | INTEGER | Yes | Optional user estimate of late-night phone minutes |
| `main_phone_purpose` | TEXT | No | `STUDY`, `MIXED`, `LEISURE`, or `UNKNOWN`; default `UNKNOWN` |

### `daily_usage`

| Column | SQLite type | Null? | Meaning |
|---|---|---:|---|
| `date_key` | TEXT | No | Primary key; local date |
| `screen_time_millis` | INTEGER | No | Aggregate foreground duration in milliseconds |
| `apps_with_usage` | INTEGER | No | Count of apps with usage; app names are not stored here |
| `sampled_at_millis` | INTEGER | No | Time the aggregate was sampled |
| `observation_status` | TEXT | No | `COMPLETE`, `PARTIAL`, or `LEGACY_UNVERIFIED`; default `LEGACY_UNVERIFIED` |

### `app_daily_usage`

| Column | SQLite type | Null? | Meaning |
|---|---|---:|---|
| `date_key` | TEXT | No | Local date |
| `package_name` | TEXT | No | Package identifier, retained locally for detailed attribution |
| `app_label` | TEXT | No | Display label resolved on device |
| `category` | TEXT | Yes | Optional app category |
| `foreground_millis` | INTEGER | No | App foreground duration for the date |

Composite primary key: (`date_key`, `package_name`). This table is separate from the privacy-preserving daily aggregate. Current collection may leave it empty if only daily aggregate events are available.

### `hourly_usage`

| Column | SQLite type | Null? | Meaning |
|---|---|---:|---|
| `date_key` | TEXT | No | Local date |
| `hour` | INTEGER | No | Local clock hour (0–23) |
| `foreground_millis` | INTEGER | No | Aggregate foreground duration for the hour |

Composite primary key: (`date_key`, `hour`).

### `collection_metadata`

| Column | SQLite type | Null? | Meaning |
|---|---|---:|---|
| `key` | TEXT | No | Metadata key, primary key |
| `long_value` | INTEGER | No | Stored timestamp/counter value |

Used for collector metadata such as the last successful background collection timestamp.

### `habit_completions`

| Column | SQLite type | Null? | Meaning |
|---|---|---:|---|
| `date_key` | TEXT | No | Local date |
| `habit_id` | TEXT | No | Practice/habit identifier |
| `completed_at_millis` | INTEGER | No | Completion timestamp |

Composite primary key: (`date_key`, `habit_id`).

### `daily_practices`

| Column | SQLite type | Null? | Meaning |
|---|---|---:|---|
| `id` | TEXT | No | Primary key |
| `title` | TEXT | No | Practice title |
| `description` | TEXT | No | Practice description |
| `duration` | TEXT | No | Suggested duration label |
| `is_focus_linked` | INTEGER | No | Boolean-like flag; default `0` |

### `focus_tasks`

| Column | SQLite type | Null? | Meaning |
|---|---|---:|---|
| `id` | INTEGER | No | Primary key, auto-increment |
| `title` | TEXT | No | Task title |
| `is_completed` | INTEGER | No | Boolean-like flag; default `0` |
| `created_at_millis` | INTEGER | No | Creation timestamp |
| `scheduled_at_millis` | INTEGER | Yes | Optional scheduled start |
| `duration_minutes` | INTEGER | No | Focus duration; default `25` |
| `session_started_at_millis` | INTEGER | Yes | Optional actual session start |
| `session_completed_at_millis` | INTEGER | Yes | Optional completion timestamp |

### `late_night_windows`

| Column | SQLite type | Null? | Meaning |
|---|---|---:|---|
| `date_key` | TEXT | No | Primary key; night-window date |
| `collected_at_millis` | INTEGER | No | Time the window was collected |

### `late_night_usage`

| Column | SQLite type | Null? | Meaning |
|---|---|---:|---|
| `date_key` | TEXT | No | Night-window date |
| `package_name` | TEXT | No | Android package identifier |
| `app_label` | TEXT | No | Display label resolved on device |
| `foreground_millis` | INTEGER | No | App foreground duration in milliseconds |
| `activity` | TEXT | Yes | User-reviewed activity category |
| `activity_detail` | TEXT | Yes | Optional user-entered activity detail |
| `intentional` | INTEGER | Yes | Optional boolean-like user response |
| `productive` | INTEGER | Yes | Optional boolean-like productivity review |

Composite primary key: (`date_key`, `package_name`). `productive = 0` is the unproductive review state; `productive = 1` is productive; `NULL` means not yet reviewed. `intentional` follows the same nullable 0/1 convention.

### Relationship overview

- `daily_usage` and `daily_check_ins` are each keyed by `date_key`; insights combine them by date.
- `habit_completions` records a completion per date and habit ID.
- `daily_practices` defines the practices that can be completed.
- `focus_tasks` stores the user's to-do items and associated focus-session timestamps.
- `late_night_windows` records which nightly collection completed.
- `late_night_usage` stores per-app rows for a night and the user's review decisions.
- `app_daily_usage` and `hourly_usage` store optional detailed attribution separately from the daily aggregate; they can be empty when the collector only has aggregate observations.
- `collection_metadata` stores collector status timestamps/counters.

The current DDL does not declare SQL foreign-key constraints. Relationships are maintained by application code.

## 4. Useful read-only SQL queries

### List tables and schema

```sql
SELECT name, sql
FROM sqlite_master
WHERE type = 'table'
ORDER BY name;
```

### Latest daily screen-time records (convert milliseconds to minutes)

```sql
SELECT
    date_key,
    ROUND(screen_time_millis / 60000.0, 1) AS screen_time_minutes,
    apps_with_usage,
    observation_status,
    datetime(sampled_at_millis / 1000, 'unixepoch', 'localtime') AS sampled_local
FROM daily_usage
ORDER BY date_key DESC
LIMIT 14;
```

### Daily check-ins

```sql
SELECT
    date_key,
    stress_level,
    ROUND(sleep_minutes / 60.0, 2) AS sleep_hours,
    sleep_quality,
    late_night_phone_minutes,
    main_phone_purpose
FROM daily_check_ins
ORDER BY date_key DESC
LIMIT 14;
```

### Combine screen time with check-in values

```sql
SELECT
    u.date_key,
    ROUND(u.screen_time_millis / 60000.0, 1) AS screen_minutes,
    u.observation_status,
    c.stress_level,
    ROUND(c.sleep_minutes / 60.0, 2) AS sleep_hours,
    c.sleep_quality,
    c.main_phone_purpose
FROM daily_usage AS u
LEFT JOIN daily_check_ins AS c ON c.date_key = u.date_key
ORDER BY u.date_key DESC;
```

### Per-app late-night usage for one date

Replace the example date with a real `date_key` present in your database.

```sql
SELECT
    app_label,
    package_name,
    ROUND(foreground_millis / 60000.0, 1) AS minutes,
    activity,
    activity_detail,
    intentional,
    productive
FROM late_night_usage
WHERE date_key = '2026-11-30'
ORDER BY foreground_millis DESC;
```

### Unreviewed late-night rows

```sql
SELECT date_key, app_label,
       ROUND(foreground_millis / 60000.0, 1) AS minutes
FROM late_night_usage
WHERE productive IS NULL
ORDER BY date_key DESC, foreground_millis DESC;
```

### Completed habits by day

```sql
SELECT date_key, habit_id,
       datetime(completed_at_millis / 1000, 'unixepoch', 'localtime') AS completed_local
FROM habit_completions
ORDER BY date_key DESC, completed_at_millis DESC;
```

### Daily practices and focus tasks

```sql
SELECT * FROM daily_practices ORDER BY title;

SELECT id, title, is_completed, scheduled_at_millis, duration_minutes,
       session_started_at_millis, session_completed_at_millis
FROM focus_tasks
ORDER BY id DESC;
```

### Collection coverage

```sql
SELECT * FROM late_night_windows ORDER BY date_key DESC;

SELECT date_key, observation_status, COUNT(*) AS rows
FROM daily_usage
GROUP BY date_key, observation_status
ORDER BY date_key DESC;
```

## 5. How the app writes data

| User/device event | Table(s) updated | Main code |
|---|---|---|
| Daily check-in saved | `daily_check_ins` | `ResilioDatabase.saveCheckIn()` |
| Screen-time snapshot collected | `daily_usage` | `saveUsageSnapshot()` / `replaceRecentUsageSnapshots()` |
| Late-night collection completed | `late_night_usage`, `late_night_windows` | `replaceLateNightUsage()`, `markLateNightWindowCollected()` |
| Productivity review changed | `late_night_usage` | `saveLateNightReview()` |
| Practice created/deleted | `daily_practices` | `addDailyPractice()`, `deleteDailyPractice()` |
| Habit completed/uncompleted | `habit_completions` | `setHabitCompleted()` |
| Focus task created/updated/deleted | `focus_tasks` | `addFocusTask()`, `markFocusTaskStarted()`, `setFocusTaskCompleted()`, `deleteFocusTask()` |

## 6. Safety and interpretation

- Prefer `SELECT` queries while inspecting a live user database. Do not run `DELETE`, `UPDATE`, `DROP` or schema-changing SQL unless you intentionally want to alter the app's records.
- Do not share database copies publicly: they may contain sensitive personal wellbeing and app-usage information.
- Daily screen time is an aggregate from Android Usage Access; per-app names are stored only for the separate late-night review feature.
- Check-in stress, sleep and sleep quality are user-reported, not sensor measurements.
- `daily_usage.observation_status` matters when interpreting historical totals; `LEGACY_UNVERIFIED` does not prove full collection coverage.
- The database schema is defined by the source code, not by the CSV export. CSV is a portable export, not a live SQLite database.
