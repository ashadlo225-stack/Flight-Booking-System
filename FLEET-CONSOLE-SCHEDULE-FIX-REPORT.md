# Fleet Console — Automatic Flight Schedule Loading (Fix Report)

Date: 2026-10-13
Area: `frontend/src/app/features/admin/fleet-console` (route `/aircraft/console`)
Branch: `master` — no commits created.

---

## 1. Root cause

The schedules **were** being fetched automatically all along (`ngOnInit → loadData() → loadSchedules()`,
`GET /api/flights/schedules` returns 200 with 12 schedules). The blank rows were a **rendering
failure**, not a data problem:

* The backend returns `operatingDays` as a **comma separated string**
  (`"MONDAY,TUESDAY,WEDNESDAY,…"`), with the parsed array in `operatingDaysList`.
* The template bound `*ngFor` directly to that string:

  ```html
  <span *ngFor="let day of (s.operatingDays || [])">…</span>
  ```

* Angular therefore threw, on every change-detection pass:

  ```
  ERROR RuntimeError: NG02200: Cannot find a differ supporting object
  'MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY,SATURDAY,SUNDAY' of type 'string'.
  NgFor only supports binding to Iterables, such as Arrays.
      at _NgForOf.ngDoCheck (...)
      at FleetConsoleComponent_div_83_div_19_tr_21_Template (chunk-K7QDCSBJ.js:936)
  ```

* `NgForOf.ngDoCheck` throws while the row views are being created/checked, which **aborts the
  change-detection pass**. Everything already rendered survives; every row after the failing one
  keeps its empty `<td>` elements and never receives its interpolations. Each later interaction
  (click) starts a new pass that gets one row further before throwing again — the exact
  "some rows appear blank, data appears only after I click" symptom reported.

Reproduced in the live app before the fix (same 12 schedules returned by the API):

| Row | Rendered cells before the fix |
|-----|------------------------------|
| 1 | all but *Operating Days* |
| 2 | first 3 cells only |
| 3–12 | **only the Actions column** (7 of 8 cells empty) |

Component state at that moment contained complete data for all 12 schedules
(`window.ng.getComponent(...).scheduleList[0..11]`), proving the fault was in the view.

Additional gaps found while tracing the flow:

* No empty state for the schedules table — an empty response rendered a blank area.
* No error state/retry — a failed request silently wiped the list (`scheduleList = []`).
* No protection against overlapping `loadSchedules()` calls.

## 2. Files changed

| File | Change |
|------|--------|
| `frontend/src/app/features/admin/fleet-console/fleet-console.component.ts` | `loadSchedules()` normalises every schedule through the new `normalizeSchedule()`/`scheduleDays()` helpers so `operatingDays` is always a real array; added `schedulesError` + in-flight guard; failures keep existing rows and surface a message; `toggleScheduleStatus()` re-reads the queue after a status change |
| `frontend/src/app/features/admin/fleet-console/fleet-console.component.html` | Day chips now iterate `scheduleDays(s)` (plus a `—` fallback); added the load-failure banner with **Retry**; added the empty state ("No weekly schedules yet" + create button); added the API's `generatedFlightsCount` to the validity column |

No backend, DTO, service, gateway, auth or routing change was needed; no other component iterates
`operatingDays` (checked), so the bug class exists only here.

## 3. Exact fix

```ts
// before: bound *ngFor straight to the API's comma separated string → NG02200
this.scheduleList = list || [];

// after: normalise once, so the view always iterates an array
this.scheduleList = (list || []).map(s => this.normalizeSchedule(s));

/** Guarantees operatingDays / operatingDaysList are arrays for every payload shape. */
private normalizeSchedule(schedule: WeeklySchedule): WeeklySchedule {
  const days = this.scheduleDays(schedule);
  return { ...schedule, operatingDays: days, operatingDaysList: days };
}

/** Accepts the API's string, an array, or the parsed operatingDaysList. */
public scheduleDays(schedule: WeeklySchedule | null | undefined): string[] { … }
```

`loadSchedules()` also:

* skips a call when one is already in flight (`schedulesRequestInFlight`),
* sets `schedulesError` (and keeps previously loaded rows) instead of clearing the list on failure,
* always clears `isSchedulesLoading`, so the spinner can never hang.

## 4. Verification (live stack: gateway 8080, flight-service 8082, Angular dev server 4200)

| # | Requirement | Result |
|---|-------------|--------|
| 1 | Opening `/aircraft/console` triggers the API automatically | **PASS** — one `GET /api/flights/schedules → 200` fires on load with no interaction (network log) |
| 2 | Schedule details appear without clicking a button | **PASS** — tab badge already reads `📅 Weekly Schedules 12` from the fresh load; switching to the tab shows **12 rows, 0 blank rows**, 7 day chips per row |
| 3 | Browser refresh behaves the same | **PASS** — repeated clean reloads: 1 request, no `NG02200` in the console, badge 12 |
| 4 | Slow response shows a loading indicator, not blank rows | **PASS** — with the response delayed 2 s: spinner visible, 0 rows rendered, no misleading empty/error state; rows appear when it lands |
| 5 | Empty response shows an empty state | **PASS (injected payload)** — "No weekly schedules yet" + create button, no table. The live DB has 12 schedules and deleting data was not allowed, so this was exercised with an injected empty response |
| 6 | Failed request shows an error + retry | **PASS (real failure)** — flight-service stopped → gateway 500 → banner "Schedules unavailable … ↻ Retry", no table; service restarted → one real **Retry** click → error cleared, 12 rows with full data |
| 7 | Generate Flights / Suspend / Reactivate still work | **PASS** — UI Suspend persisted (`GET /api/flights/schedules/1` → `SUSPENDED`), toast "Schedule SW-101 is now SUSPENDED", Activate restored `ACTIVE`; Generate Flights returned "0 individual flights generated" (backend is idempotent — all 46 instances already existed), flight inventory unchanged 562 → 562, no duplicate flight numbers |
| 8 | No duplicate API calls / duplicate rows | **PASS** — 3 back-to-back `loadSchedules()` calls produced exactly **1** request; one Refresh click = 1 request; 12 rows with 12 unique schedule codes |
| 9 | Other tabs unaffected | **PASS** — Aircraft tab 3 rows, Meals tab 7 rows, both 0 blank rows |
| 10 | Booking / payment unaffected | **PASS** — live booking + payment regression 9/9 (booking `BK-7078108D`, payment `SUCCESS`); `GET /api/search/flights`, `GET /api/bookings/user/13`, `GET /api/flights` all 200 |
| 11 | Production build + automated tests | Production build **PASS** (`npm run build` exit 0, `fleet-console-component` chunk built; only the pre-existing unrelated `admin-dashboard.component.css` budget warning). Angular unit tests **NOT RUN** — `angular.json` has **no `test` target** and there is no `karma.conf.js`, so `ng test` cannot start in this project |

Artifacts left by testing (no existing data deleted): booking `BK-7078108D` + its payment from the
regression run; schedule 1 was returned to `ACTIVE`.

## 5. Known limitations / follow-up

1. `ng test` is not runnable in this repository (no test architect target), so the fix is covered by
   build + live browser verification only. Adding a `test` target would let a spec assert
   `scheduleDays()` normalisation and the four UI states.
2. The empty state was verified with an injected response (deleting the 12 live schedules was not
   permitted).
3. The backend still sends `operatingDays` as a string in `WeeklyScheduleResponse`; the frontend now
   tolerates both. Cleaning this up server-side (always return the array) would remove the
   dual-shape contract.
4. `operatingDays` remains typed `string | string[]` in `flight.models.ts` — other consumers
   (`search-dashboard`) already handle both, but a single canonical type would be safer.
5. The duplicate-request guard is per component instance; it does not deduplicate calls across
   separate tabs/instances of the console.
