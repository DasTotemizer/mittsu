# Roadmap and known limitations

## Phase 1 (done)

- Kotlin + Compose + Material 3 project on AGP 9.5, compileSdk 37.2, targetSdk 36 (Android 16), minSdk 26.
- Dependencies for later phases already wired: Retrofit, OkHttp, kotlinx.serialization, Room (KSP),
  DataStore, WorkManager, Custom Tabs.
- App shell: bottom navigation (Today, Practice, Progress, Settings) plus Reviews, Lessons and Holiday routes.
- Dashboard on clearly labelled sample data: level, reviews due now, total outstanding, lessons,
  daily target progress, next review, 24 h forecast, SRS distribution, recent accuracy, actions.
- Settings persisted with DataStore: theme (system/light/dark), difficulty, review mode, daily target 10–150.
- Holiday screen already opens WaniKani's account settings in a Custom Tab.
- 21 unit and UI tests.

## Phase 2 (done)

- Personal access token sign-in: format check, validated with `GET /user` before it is saved,
  stored AES-256-GCM encrypted with an Android Keystore key, excluded from backups, never logged.
- WaniKani API v2 client (Retrofit + OkHttp + kotlinx.serialization): `Authorization: Bearer` and
  `Wanikani-Revision: 20170710` headers, pagination via `pages.next_url`, rate-limit handling that
  waits for `RateLimit-Reset`, retries on 5xx, clear errors for 401/403/network.
- Room cache of user, subjects (radicals, kanji, vocabulary, kana vocabulary with meanings, auxiliary
  meanings, readings, mnemonics, hints, context sentences), assignments, review statistics and SRS
  systems. Incremental sync with `updated_after` after the first full download.
- Response validation: subjects that would make unsafe questions (no accepted meaning, kanji or
  vocabulary with no accepted reading, no characters or image) are skipped.
- Dashboard shows the real level, reviews due now, lessons available, next review, 24 h forecast,
  SRS distribution and all-time accuracy. Recomputed every minute; pull to refresh; works offline
  from the cache, with a banner when a sync fails or the token stops working.
- Settings: account details, Sync now, Disconnect (removes token and cache).
- Reads WaniKani's Vacation Mode status and shows it (read-only).
- 55 unit and UI tests, including a scripted fake WaniKani server.

## Phase 3 (done)

- Three-answer question generator (`quiz/QuestionGenerator.kt`): one correct answer (the primary
  meaning or reading) and two distractors from real cached WaniKani subjects.
- Safety rules, enforced before any difficulty preference and re-checked by `QuestionSafety`:
  - no distractor equals any accepted meaning, whitelisted synonym or reading of the subject,
    including readings WaniKani shows but doesn't accept (e.g. ひと for 一);
  - a candidate subject sharing any accepted meaning or reading with the target is rejected
    entirely (大きい "Big, Large" never appears for 大; 山 さん never appears for 三 さん);
  - meanings compared case- and "to"-insensitively, readings compared with katakana folded to hiragana;
  - subjects with identical characters are never mixed; distractors are never synonyms of each other;
  - pool widens from same type near level → same type → any type; if still short, a three-button
    self-check is used instead of a misleading question.
- Difficulty only reorders safe candidates: Easy picks clearly different answers, Normal similar
  level and type, Hard visually similar kanji, shared components, similar readings and word shapes.
- Adaptive difficulty: starts Normal, steps up after ≥90% over 10 answers, down below 70%.
- Quiz session engine shared with real reviews: meaning and reading tracked separately, incorrect
  counts per type, wrong answers come back 3–6 questions later, items complete exactly once when every
  required type is correct, serializable snapshot for session recovery.
- Quiz screen: large characters, clear meaning/reading banner, subject type and level, three large
  answer cards, instant colour/icon feedback with the correct answer and a short explanation,
  haptics, progress, difficulty shown, end early, summary with meaning/reading accuracy.
- Quick practice (Practice tab): 10 learned subjects, using your settings. Never contacts WaniKani.
- Settings: adaptive difficulty, question focus (mixed / meaning / reading), shuffle answer positions.
- 102 tests.

## Phase 4 (done): real reviews

- Reviews screen: due count, session size (10 / 20 / 50 / All, default from the review mode and
  today's target), unfinished-session resume, waiting-to-send banner and refused reviews.
- Only assignments WaniKani says are due now (`available_at` in the past, SRS stages 1 to 8) are asked,
  oldest first. Meaning is always asked; reading too for kanji and vocabulary.
- A review is sent only when every required answer is correct, with separate wrong-answer counts for
  meaning and reading, and `created_at` set to when it was finished. If WaniKani rejects the phone's
  clock, it is sent once more without `created_at`.
- Outbox: each finished review is written to `pending_reviews` (Room v2, auto-migrated from v1)
  before anything is sent. The unique (assignment, available_at) key makes a second copy impossible;
  a mutex stops two senders from overlapping; 5xx errors on POST are not retried blindly.
- Sending happens straight away, again on app start and when the Reviews screen opens, and through
  WorkManager once a connection is available. Network, server and token problems keep the review
  waiting. A 422 sets it aside as refused and shows WaniKani's reason.
- The session is saved after every answer. Resuming skips anything that was reviewed elsewhere meanwhile.
- Subjects that would need the self-check fallback (or are image-only radicals, or are not downloaded)
  are left out of real sessions and stay due on WaniKani untouched.
- "Reviews today" on the dashboard now counts reviews finished in Mittsu today.

## Phase 5 (done): lessons and practice

- Lessons screen: available lessons in WaniKani's order (level, then lesson position), batches of
  3, 5 or 10, then teaching cards with meanings, readings, components, mnemonics (WaniKani markup
  coloured, never rendered as HTML), hints and context sentences.
- A three-answer quiz over each batch. A lesson is finished on WaniKani (PUT /assignments/{id}/start,
  with `started_at` set to when it was answered correctly) only once every required answer is right.
- The same outbox pattern as reviews: `pending_lesson_starts` (Room v3, auto-migrated), stored before
  sending, unique per assignment, no blind retry after 5xx, retried by WorkManager and on app start.
- Lessons Mittsu can't quiz with three fair answers are left for the WaniKani website and counted.
- Custom practice: level range, subject types, SRS stages, weak subjects only (under 80% correct on
  WaniKani, weakest first) and session size. Practice still has no access to any write endpoint.

## Phase 6 (done): smart review management

- `ReviewPlan` (pure, unit tested) works out today's goal for the chosen mode:
  - **Standard**: no goal; everything due is offered.
  - **Daily Balance**: the daily target (10 to 150), oldest first, with an estimate of how many days
    the backlog takes to clear (using the next 24 hours of WaniKani's schedule as the arrival rate).
  - **Gentle Recovery**: starts at half the target and adds 5 for each day you've reviewed since
    switching it on, up to the full target. Apprentice items are asked first.
- Lessons are flagged "catch up first" (advice only) while the backlog exceeds the day's goal
  (Recovery) or two days' target (Daily Balance). The dashboard suggests Gentle Recovery when
  more than max(3 x target, 150) reviews are due.
- A local `daily_log` table (Room v4) records reviews and lessons finished each day. It feeds
  "today", the recovery ramp, and Phase 8's history.
- None of this changes WaniKani's schedule.

## Phase 7 (done): Holiday Mode

- Plan a break in Mittsu: dates (Material date range picker), an optional keep-warm goal (5, 10 or
  20 a day, or none) and "ease back in", which switches to Gentle Recovery on the first day back.
- While away the review plan has no goal (or the keep-warm goal), no recovery nudges, and lessons
  are flagged as best left alone. Before leaving, a forecast counts reviews already scheduled to come
  due by the last day, and lessons within 3 days of leaving get a warning.
- "I'm back early" ends the holiday yesterday; a finished plan is cleared a week after the return.
- WaniKani Vacation Mode: the screen links to https://www.wanikani.com/settings/account and shows
  "On" only when WaniKani's account data has `current_vacation_started_at`. "I've changed it, check
  again" re-reads the account. Mittsu never assumes it is on.
- The plan is stored locally (DataStore, JSON); nothing is sent to WaniKani or anywhere else.

## Phase 8 (done): statistics, polish and offline

- **Progress** screen, read entirely from the local cache so it works offline:
  - Level progress (kanji passed on the current level against the 90% WaniKani needs).
  - Streak, reviews this week and in the last 30 days, and a 14-day chart of reviews done in Mittsu
    with the share answered right first time.
  - All-time meaning and reading accuracy from WaniKani's review statistics, and the SRS stages.
  - Reviews coming up on each of the next 7 days, and the 5 trickiest subjects, with a shortcut to
    practise weak subjects (practice never writes to WaniKani).
- Custom practice choices are remembered between launches (DataStore, this phone only).
- An offline banner on every screen. When the connection comes back, waiting reviews and lessons are
  sent and WaniKani data is refreshed if it is stale.
- Disconnecting warns when reviews or lessons haven't reached WaniKani yet.

## Known limitations so far

- Sample data is shown until an account is connected (labelled in the UI).
- **Reviews completed today** is counted from reviews finished in Mittsu.
  WaniKani's API no longer lists past reviews, so reviews done on the website or other apps today
  can't be counted.
- Accuracy is all-time, from WaniKani's review statistics. Per-session accuracy arrives with Phase 4.
- WaniKani does not say which permissions a token has. A token without `reviews:create` or
  `assignments:start` will connect fine and only fail when submitting (handled with a clear message).
- Tested against a scripted fake server and the real API's error responses; not yet with a live token.
- If a review's send succeeds but the reply is lost, the retry is refused by WaniKani (already done)
  and shows as "not accepted"; the review itself did count. Nothing is ever recorded twice.
- Ending a session early sends only fully answered subjects. Partly answered ones stay due.
- Disconnecting the account discards reviews still waiting to be sent (a warning says how many).
- A lesson batch in progress is not saved if the app is closed; nothing is lost on WaniKani, the
  lessons simply stay available.
- Progress history covers only reviews and lessons done in Mittsu, since the API no longer lists past reviews.
- Radicals that WaniKani shows only as an image (no character) are left out of quizzes for now.
- Portrait-only by design.
- Fonts use the system serif and sans-serif families (no bundled font files yet).

## WaniKani API limitations to design around

- **Vacation Mode cannot be changed through the API.** Mittsu links to the official settings page and
  only records what the user confirms.
- **Lessons are started with `PUT /assignments/{id}/start`;** reviews are submitted with `POST /reviews`.
  Mittsu will never use one for the other.
- **Daily targets cannot change WaniKani due dates.** They limit how many reviews Mittsu offers in a
  session and always show the true outstanding count.
