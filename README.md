# ArmaStay

Hotel rooms and private-home rentals in Armenia: Spring Boot backend (`4040`) + React frontend (`7071`).

## What it does

- Search and book hotels and houses across Armenia, pay with Stripe, interface in Armenian, Russian and English
- AI chat that understands requests like "quiet place near the concert, don't overpay" and answers only with data from the catalog
- Events (concerts, festivals, sport): stays near the venue, demand index, price suggestions for hosts
- Listing honesty: host promises checked against guest reviews, with review-trust checks against fake reviews
- Price traffic light: is the price for these dates the usual one, and how to pay less
- Event-protected bookings, routes through Armenia in one booking, trips suggested from one message
- Favorites that show what changed since you saved a place

## Tech stack

- **Backend:** Java 21, Spring Boot 3.2, Spring Security (JWT), Spring Data JPA, MySQL 8, Flyway, Stripe, Cloudinary
- **Frontend:** React 18 (Create React App), Jest
- **AI:** any OpenAI-compatible endpoint (local Ollama or Groq)
- **CI:** GitHub Actions (`.github/workflows/ci.yml`)

## Project structure

```
backend/    Spring Boot API (package com.armastay), Flyway migrations, seed data and scripts
frontend/   React app
scripts/    demo_reset.ps1
docs/       photo credits for the seed catalog
```

## Run locally

1. Copy `backend/.env.example` to `backend/.env` and fill in secrets.
2. Copy `frontend/.env.example` to `frontend/.env` and fill in public keys. Set `REACT_APP_API_URL` if the API is not `http://localhost:4040`.
3. Start MySQL and create database `hotel_booking_db` (or set `DB_URL` / `DB_USERNAME` / `DB_PASSWORD`). Local default password in `application.properties` is `1111` via `${DB_PASSWORD:1111}` so IntelliJ can start without env; override it in `.env` for anything else.
4. Backend:

```bash
cd "backend"
.\mvnw.cmd spring-boot:run
```

5. Frontend:

```bash
cd "frontend"
npm start
```

Minimum backend env for the app: `JWT_SECRET`, `DB_PASSWORD`, plus Cloudinary, Mail, reCAPTCHA, Stripe as needed.

Do not put live Stripe, Cloudinary, mail, or JWT secrets in `application.properties`. That file uses `${ENV_VAR}` (with a local MySQL password default). `.env` is gitignored; keep real keys out of git.

## Tests

Backend unit tests (no database needed):

```bash
cd "backend"
.\mvnw.cmd test
```

MySQL integration tests (`*DbTest`: migrations from V1, search queries, constraints, parallel booking, password-reset attempts) run only when `IT_DB_URL` is set. They **drop and recreate** the named database, so use a throwaway name:

```powershell
$env:IT_DB_URL="jdbc:mysql://localhost:3306/hotel_booking_it"; $env:IT_DB_USERNAME="root"; $env:IT_DB_PASSWORD="<your MySQL password>"
.\mvnw.cmd test
```

Coverage report: `backend/target/site/jacoco/index.html` after `mvnw test`.

Frontend: `npm run test:ci` (all tests once) or `npm run test:coverage`.

CI: `.github/workflows/ci.yml` runs both on GitHub with a MySQL service.

## Dev seed data

The jar defaults to `prod` (no demo seed). Local `backend/.env` sets `SPRING_PROFILES_ACTIVE=dev`, and on the **first start against an empty database** that profile loads a demo catalog (not Flyway, not used in `prod`):

- **115 listings in 16 real Armenian towns**: **50 real hotels** from OpenStreetMap (65 rooms: 15 hotels list Standard and Deluxe, the rest one room) and **50 houses** — 48 invented houses plus 2 houses of the demo host (Sevan — approved, Dilijan — pending review)
- Hotels are real places (name, street, position © OpenStreetMap contributors, ODbL), but **prices and availability are invented** test values, hotels get **no invented reviews**, and each listing says the hotel does not work with ArmaStay — for the local demo only, not for a public site. Houses and their hosts are invented; towns are real
- **3–5 free-licensed Wikimedia Commons photos per listing** with author and license (`docs/seed-photo-credits.md`): 22 hotels show their own photos; room, bathroom and living-room photos are illustrations
- 19 users: 16 guests, 2 seed admins, 1 `LANDLORD` host
- Past stays behind every review, future stays on calendars, a Yerevan Deluxe occupied **10–15 October**, one cancelled stay, and an incoming booking on the host's Sevan house (`SEED-HOST-INCOMING`)
- About three quarters of the listings have reviews, with averages from weak (~2.5) to excellent (~4.8)

Catalog source: `backend/src/main/resources/seed/catalog.json`, generated offline by `python backend/scripts/seed/build_catalog.py` from `backend/scripts/seed/data/` (refresh that data with `python backend/scripts/seed/fetch_sources.py`; it calls the OpenStreetMap Overpass and Wikimedia Commons APIs).

**To load a new catalog**, drop and recreate the database; the seeder skips a database that already has the seed users:

```sql
DROP DATABASE hotel_booking_db; CREATE DATABASE hotel_booking_db CHARACTER SET utf8mb4;
```

Seed guest: `seed.user01@armastay.local` / `Test1234!`  
Seed host: `seed.host01@armastay.local` / `Test1234!` (sign in as **Host**)  
Seed admin: `seed.admin01@armastay.local` / `Test1234!`  
Platform admin (`DataInitializer`, **dev profile only**): `admin@armastay.local` / `Test1234!` (override with `APP_ADMIN_EMAIL` / `APP_ADMIN_PASSWORD`). Production (`SPRING_PROFILES_ACTIVE=prod`) does not create this user.

Disable seed in production: `SPRING_PROFILES_ACTIVE=prod` (or any profile other than `dev`). Re-run is idempotent: if the marker user already exists, seeding is skipped.

### Prepare the demo

Before a show, press **Admin → "Prepare the demo"**, or run `scripts/demo_reset.ps1` from the repository root. Both first show the database name and how many rows would be deleted (`GET /admin/demo/preview`, changes nothing). You confirm by typing that name: without the exact name `POST /admin/demo/reset` returns 400 and changes nothing. There is no way to skip this step. Old bookings, routes and favorites of the seed accounts are deleted, and the demo listings and events come back with dates from today. The result lists which scenes are ready. Data of other accounts is not changed. The endpoint exists only in the `dev` profile (never with `prod`); `DEMO_RESET_ENABLED=false` turns it off.

## AI Chat

Authenticated users can open **AI Chat** (`/chat`) and search rooms in natural language.

AI chat uses any OpenAI-compatible endpoint. The repo default is **local Ollama**. Install [Ollama](https://ollama.com), then:

```powershell
ollama pull qwen2.5:3b
```

Defaults: `AI_OPENAI_BASE_URL=http://127.0.0.1:11434/v1`, `AI_OPENAI_MODEL=qwen2.5:3b`, dummy `AI_OPENAI_API_KEY=ollama`.

This project's `backend/.env` points the chat at Groq's free model `openai/gpt-oss-120b` (`AI_OPENAI_BASE_URL=https://api.groq.com/openai/v1`). Put a key from [Groq console](https://console.groq.com/keys) in `AI_OPENAI_API_KEY` and restart the backend.

If the provider is down or the key is missing, chat returns an AI provider error instead of a room search.

Example prompts:

- `Find Deluxe in Yerevan under 200 with good rating`
- `Найди Deluxe в Ереване с хорошим рейтингом с 10 по 15 октября`
- `What cities do you have?`
- `Show available Standard rooms in Sevan from 2026-09-10 to 2026-09-12`

Search filters are read from each message in one of three ways, set by `AI_INTENT_MODE` (`ai.intent.mode`):

| Mode | What happens |
|------|--------------|
| `hybrid` (default) | The model returns the filters as JSON (strict schema, `SearchIntentExtractor`); if the provider fails or finds no filters, the regex fast path (`DirectSearchFastPath`) runs instead |
| `structured` | Only the model's JSON extraction |
| `regex` | Only the regex fast path; no extra model call per message |

The client sends `response_format: json_schema` and retries with `json_object` when a provider rejects it (`AI_STRUCTURED_MAX_TOKENS`, default 800). With a slow local model, `regex` keeps replies fast.
Live check against a real provider (not part of normal tests): set `AI_LIVE_BASE_URL`, `AI_LIVE_MODEL`, `AI_LIVE_API_KEY` and run `mvnw test -Dtest=SearchIntentLiveCheck`.

The model never talks to the database directly. It can only call whitelist tools (`search_rooms`, `search_available_rooms`, `get_room_by_id`, `list_room_types`, `list_cities`, `search_events`, `get_room_reviews`, `get_listing_honesty`, `list_my_favorites`).

Places the search understands: 41 hand-picked towns with stay tags (`CityGeoCatalog`), then about 1,200 Armenian towns and villages from [GeoNames](https://www.geonames.org) (CC BY 4.0) in `backend/src/main/resources/geo/armenia-places.tsv`. "Near X" searches within 50 km of X. To refresh the file, download `export/dump/AM.zip` and `export/dump/alternatenames/AM.zip` from download.geonames.org and run `backend/scripts/seed/build_places.py`.

### Chat API (JWT required)

| Method | Path |
|--------|------|
| POST | `/chat/conversations` |
| GET | `/chat/conversations` |
| GET | `/chat/conversations/{id}` |
| DELETE | `/chat/conversations/{id}` |
| GET | `/chat/conversations/{id}/messages?page&size` |
| POST | `/chat/conversations/{id}/messages` |

Example:

```bash
curl -X POST http://localhost:4040/chat/conversations/1/messages \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d "{\"content\":\"Find Deluxe in Yerevan under 200 with good rating\"}"
```

Rate limits (configurable): 10 messages/minute and 60/hour per user. Concurrent LLM calls default to 5. Exceeding the message limit returns HTTP 429. Every response includes `X-Request-Id`.

Chat limits in `application.properties`:

```
ai.max-messages-per-minute=10
ai.max-messages-per-hour=60
ai.max-concurrent-llm-calls=5
```

Production start (no demo seed, no default admin): set `SPRING_PROFILES_ACTIVE=prod` and a real `DB_PASSWORD`. Local launch stays `dev`.

## Events (concerts, festivals, sport)

Events live in the `events` table (migration `V27__events.sql`). Guests and hosts only ever see `APPROVED` events; everything the AI finds starts as `PENDING_REVIEW`.

- **Extraction:** `EventExtractor` sends page text to the LLM with a JSON schema (title, dates, city, venue, popularity 1–5 with a reason, audience scope). `EventValidator` then drops an event when its start date is not written in the source text (28.11.2026, 28/11/2026, 28 ноября, November 28, նոյեմբերի 28…), when its city is not a known Armenian place, or when it is over. The text that proves the date is saved as `source_excerpt`.
- **Venues:** `backend/src/main/resources/events/venues.json` holds 12 large venues. Coordinates come from OpenStreetMap and capacity from Wikidata (P1083), with a source link in every entry. An unknown venue gets its city centre and `venue_approximate = true`.
- **Source:** `TktAmEventSource` reads the tkt.am concert listing (its robots.txt allows everything; checked 2026-11-11) with a 2-second pause between pages. The daily `EventCollectorJob` is **off** unless `EVENTS_COLLECTOR_ENABLED=true`.
- **Demo events:** in the `dev` profile, `DemoEventSeeder` adds 6 invented events marked `is_demo = true` (titles start with "Demo:"), dated relative to today, so the demo works offline.

- **Guest side:** the chat tool `search_events` finds approved upcoming events (names match across Russian, English and Armenian spelling). Room searches take `nearEventId`: rooms within `EVENTS_NEAR_RADIUS_KM` (default 15) of the venue, for the event days unless other dates are given, closest first. In the chat, "еду на концерт X, найди жильё рядом" gives the event (dates, venue, source) and each stay with its distance to the venue; several matches give a question, none gives an honest answer.

- **Demand index:** `GET /rooms/{id}/demand?checkIn=YYYY-MM-DD&checkOut=YYYY-MM-DD` (public) lists the nights with raised demand from approved events within `EVENTS_DEMAND_RADIUS_KM` (default 30) of the listing, the events behind it, and up to three stays shifted by ±3 days with less demand. Score = Σ popularityWeight × scopeWeight × sizeWeight × (1 − km / R), for nights from the day before an event to its last day; weights and thresholds are `events.demand.*` in `application.properties`. The room page and dated chat searches show a notice **only** when an approved event is behind it.

- **Host price suggestions:** once a day (`EVENTS_PRICING_ENABLED`, default on; admins can run `POST /admin/pricing/run`) every approved listing gets suggestions for the next 90 days: `multiplier = 1 + clamp(k × Σ impact × (0.5 + 0.5 × occupied share), 0, cap)`, rounded to 0.05 (`events.pricing.k=0.5`, `cap=0.40`). Occupied share = listings of the same kind in the same city with a stay that night. The reason is a template ("+25%: event, date, N km from the listing. Source: …"), never model text. Table `price_adjustments` (migration `V28`).
- **The host decides:** `GET /landlord/rooms/{id}/price-suggestions?lang=ru`, `POST …/price-suggestions/{sid}/accept`, `…/{sid}/reject`, `…/accept-all` (page: My listings → Event prices). Accepted and rejected nights are never overwritten; past suggestions become `EXPIRED`.
- **Money:** a night costs base × the accepted multiplier, otherwise the base price (`NightlyPriceResolver`). The booking total and the Stripe amount come from the same per-night list; with no accepted suggestions the total is exactly what it was before. `GET /rooms/{id}/nightly-prices?checkIn&checkOut` (public) gives the room page the same numbers; search cards keep showing the base price. Existing bookings are not recalculated.

- **Review summary:** after a review is added, edited or deleted, `ReviewSummaryService` asks the model (JSON schema) for up to four points guests praise and four they complain about, in EN/RU/HY, and stores them (`review_summaries`, migration `V29`; at least 3 commented reviews; `REVIEWS_SUMMARY_ENABLED`). Reviews are passed as data and the prompt says not to follow instructions inside them. `GET /rooms/{id}/review-summary?lang=ru` (public) feeds the room page block; with no provider or no summary the block is not shown. The chat tool `get_room_reviews` returns the score, the summary and the five newest comments. For existing reviews (demo seed) an admin runs `POST /admin/reviews/summaries/backfill?delayMs=13000`.

Admin API (`ADMIN` role):

| Method | Path | |
|--------|------|--|
| GET | `/admin/events?status=PENDING_REVIEW` | list (status optional) |
| POST | `/admin/events` | create by hand |
| PUT | `/admin/events/{id}` | edit |
| POST | `/admin/events/{id}/approve`, `/admin/events/{id}/reject` | review |
| POST | `/admin/events/extract` | `{"text": "..."}` or `{"url": "https://..."}` → unsaved previews |
| POST | `/admin/events/batch` | save the previews you kept (as `PENDING_REVIEW`) |
| POST | `/admin/events/collect` | run the collector now |

The admin page is **Admin → Events** (`/admin/events`): paste an announcement or a URL, add an event by hand, approve or reject, run the collector, recompute host price suggestions.

## Listing honesty (promises vs reviews)

Compares what the host promises in the description ("quiet street", "fast Wi-Fi", "5 minutes to the centre") with what guests write in reviews. The model only extracts promises and review mentions, each with an exact quote that code checks against the text; statuses and the 0–100 honesty index come from a fixed formula (`HonestyAggregator`), and people make the final call.

- **Guest:** block "Promises and reviews" on the room page — promises confirmed by guests, promises guests contradict (with word-for-word quotes and the host's reply), honesty index. `GET /rooms/{id}/honesty?lang=ru` (204 when there is nothing to show).
- **Host:** My listings → Listing check (`/landlord/listings/{id}/honesty`): every promise with its status, days before a new flag goes public (14), "Edit description", a public reply (≤ 300 characters). A new flag also sends an email.
- **Admin:** Admin → Listing honesty (`/admin/honesty`): all flags with quotes, dismiss a flag with a reason, remove an inappropriate host reply (`DELETE /admin/honesty/{roomId}/{aspect}/reply`), recompute all listings (`POST /admin/honesty/backfill?delayMs=13000`), check pasted text without saving (`POST /admin/honesty/preview`).
- **Rules:** a promise is CONTRADICTED only when ≥ 2 reviews say otherwise and they are ≥ 60% (fresher reviews weigh more, half-life one year); one review is never a flag. Thresholds: `honesty.*` in `application.properties`.
- **Switches:** `HONESTY_ENABLED`, `HONESTY_PUBLISH_JOB_ENABLED`, `HONESTY_HOST_GRACE_DAYS`, `HONESTY_DEMO_ENABLED`. Without an AI provider nothing breaks: stored reports stay, the admin preview answers 503.
- **Demo:** the `dev` profile adds 6 listings named "Demo: …" (`is_demo`, migration `V32`) with prepared cases (honest, "quiet" vs night noise, "5 minutes" vs a 30-minute taxi, split Wi-Fi opinions, one review only, a prompt injection); grace is 0 in dev.

## Listing amenities (ticks that are promises)

Hosts tick amenities like on Booking — 38 in 8 categories (basics, kitchen, bathroom, outside and views, safety, house rules, accessibility, Armenian specifics: generator, water tank, tonir, view of Ararat), with icons and en/ru/hy names. **A ticked amenity is also a promise**: the listing honesty check compares it with reviews, no model needed to read it.

- **Catalog:** in code, `backend/src/main/resources/amenities/catalog.json` (`AmenityCatalog`, checked at start-up); the database keeps only codes (`room_amenities`, migration `V37`), so a new amenity needs no migration. `GET /rooms/amenities` (public).
- **Host:** amenity picker in the listing form (popular on top, search, short details: Wi-Fi speed, free/paid parking, air conditioning in every room or one). `amenities=WIFI:100,PARKING:FREE` on create/update or `PUT /landlord/rooms/{id}/amenities`; unknown codes → 400. A change sends the listing back to moderation; the admin card shows what changed since the last approval.
- **Guest:** top 6 with icons and "Show all N" on the room page; "No air conditioning" only for the 4 key amenities. Search filter `GET /rooms/search?amenities=WIFI,PARKING` (AND, one `GROUP BY … HAVING` subquery, no N+1).
- **Chat:** one dictionary for the fast path and the JSON schemas; "with AC and parking", "կայանատեղիով", follow-ups "а с парковкой?" / "убери условие про парковку" on the saved search.
- **Honesty:** Wi-Fi → `WIFI`, air conditioning/heating → `HEATING_COOLING`, parking → `PARKING`, kitchen items → `KITCHEN_EQUIPMENT`, views → `VIEW`…; amenities without an aspect are not checked; same thresholds and statuses.
- **Switches:** `HONESTY_AMENITY_PROMISES`, `AMENITIES_CHAT_ENABLED`, `AMENITIES_DEMO_ENABLED`. **Demo** (`dev`): ticks for every listing and "Demo: Sunny Top Floor near Cascade" — air conditioning ticked, three guests write about the heat → honesty flag.

## AI concierge (choices with evidence)

One message can combine an event, "quiet", "don't overpay" and "with protection if it's cancelled". The model only fills in the request fields; code checks them, searches and writes the evidence under each option ("quiet: confirmed by 4 of 5 guests · usual price · event protection"). Every number in the evidence comes from tool data.

- **Filters** (chat and `GET /rooms/search`): `confirmedAspects` (confirmed by guests in a published report; no data does not count as confirmed), `excludeContradicted`, `fairPriceOnly`, `eventProtection`.
- **A contradicted option** is named with the reason instead of silently disappearing. With no results, the chat offers to drop the one condition that blocks the most options. If the place or dates are missing, it asks one question.
- **Switches:** `CONCIERGE_ENABLED`, `CONCIERGE_DEMO_ENABLED`.

## Review trust (independent guests)

Before a review counts toward a listing honesty flag, code checks whether it looks independent. Linked accounts share one vote, a nearby competitor's review has no weight, and a sudden wave of complaints waits for an admin. Reviews are never hidden or deleted; only their weight in the honesty check changes.

- **Host:** can dispute a review (up to 3 in 30 days). **Admin:** waves, disputes and the decision journal at `/admin/review-trust`.
- **Privacy:** only salted HMAC hashes are stored, apart from bookings. Set `TRUST_HASH_SALT` (16+ characters) in `backend/.env`; **without it no signals are collected**. Other switches: `TRUST_ENABLED`, `TRUST_RETENTION_DAYS`.
- **Measured** on written scenarios: false flags in covered attacks fall from 19 to 1 of 20, but **2 of 10 real complaints lose their flag** (target 0). Unrelated friends acting together are not covered.

## Favorites that follow changes

Guests save places with a heart, and **Profile → My favorites** shows **what has changed since then**: a lower price, a new honesty flag or a new confirmation. Each save keeps a small snapshot (`favorites`, migration `V41`), and fixed code compares it with published data; no model is involved.

- **API (JWT, own favorites only):** `GET /favorites?lang`, `POST` and `DELETE /favorites/{roomId}`, `PUT /favorites/{roomId}/note`, `DELETE /favorites/entries/{favoriteId}` (for a deleted listing). Search cards get `isFavorite` from one query per page.
- **Unavailable listings** (deleted, rejected or in moderation) stay as a grey card built only from the snapshot, so unapproved edits never show.
- **Without signing in**, the heart opens the sign-in page, and the place is saved after sign-in.
- **Chat:** "show my favorites", "что из избранного свободно на 10–12 мая". `list_my_favorites` is read-only. The server sets the user, never the model's arguments, and the ordinary search checks the dates.
- **Switches:** `FAVORITES_ENABLED`, `FAVORITES_DEMO_ENABLED`. **Demo** (`dev`): five saved places for `seed.user05@armastay.local`.

### Why a night costs more (and the Egypt demo)

After choosing dates, the guest sees each night with an accepted event price: usual price → event price, the percent and the event (`GET /rooms/{id}/nightly-prices`, field `reasons`; `EventPriceReasons`). These are the same numbers the booking and Stripe use. If the event is cancelled, the accepted price still applies, but the event is no longer named.

In the `dev` profile, `DemoEgyptSeeder` adds eight **invented** hotels in the real resorts Sharm El Sheikh and Hurghada and an invented New Year gala in each town. Names, positions and prices are invented too; the free-licensed photos show other places there ([`docs/egypt-photo-credits.md`](docs/egypt-photo-credits.md)). Listings the first version created with real hotel names are renamed at start. Seven hotels have the suggested prices accepted; *Samarine Cove Resort* waits for the host. Suggestions appear at most 90 days ahead, so the scene works from early October to 31 December. `EGYPT_DEMO_ENABLED=false` turns it off. The towns and "Egypt" are also known to the search and event validation. Car routes and trips stay within Armenia. The map shows both countries: it opens on Armenia, and Egypt is reached by dragging it down.

## Price traffic light (is this price usual?)

Next to the price for chosen dates the guest sees 🟢 usual / 🟡 above usual by N% / 🔴 well above, with **why** (an event nearby with its source, or "N% more than M similar listings in this city") and **how to pay less** (cheaper dates, similar cheaper listings). Deterministic, no AI: the night prices of the stay are compared with the listing's own base price and with the median of similar approved listings (same kind, capacity, room type or ±1 room; same city, else within 25 km; fewer than 3 → "not enough data", no colour). Thresholds: `pricing.fairness.*`; switch: `PRICE_FAIRNESS_ENABLED`.

- `GET /rooms/{id}/price-fairness?checkIn&checkOut&adults&lang` (public) — full answer for the listing page.
- `POST /rooms/price-fairness/batch` `{checkIn, checkOut, adults, roomIds ≤ 30}` (public) — colours for search cards, two database queries for any number of cards.
- AI chat: `priceFairness` in dated `search_available_rooms` results and in `get_room_by_id` with dates; the deterministic answer prints one line with the icon and the main reason.


## Event-protected bookings

A booking can be linked to an event (concert, match, festival) when the venue is within 30 km and the nights overlap the event days. If the host has turned protection on, the rule is simple: **event cancelled** — full refund (or keep the booking); **event moved** — the booking moves to the new dates if they are free, otherwise a full refund. Only an admin can cancel or move an event, with a reason. Protection is a snapshot taken at booking time, so turning it off later does not take it from existing bookings. Every money operation is idempotent (row lock plus a Stripe idempotency key). Migrations `V33`, `V34`.

## Route through Armenia in one booking

The guest sets a route — for example Yerevan (2 nights) → Dilijan (2) → Sevan (1) — with a form or in words. The planner picks the best chain of stays within the budget (dynamic programming over up to 10 candidates per leg: price, rating and extra driving distance) and books everything with **one payment**. If any night cannot be booked, nothing is booked (saga with holds and compensation). Pages `/route` and `/my-routes`; switches `ROUTES_ENABLED`, `ROUTES_HOLD_MINUTES`, `ROUTES_DEMO_ENABLED`; migration `V36`. Without an AI provider the text parser answers "fill in the form" (503), and the form, planning and booking still work.

## Trip suggestions from one message

"11 days in Armenia from 5 June, nature and monasteries, two of us, up to $1200" — the system chooses the places, nights and order itself (28 places, 12 overnight towns in `resources/trips/places.json`), shows the price of the stays for the whole trip and hands the route to the all-or-nothing booking above. The request is read by the model and checked by code, with ru/en/hy rules as a fallback, so the feature works without an AI provider. Switches: `TRIPS_ENABLED`, `TRIPS_PARSE_WITH_LLM`, `TRIPS_OSRM_URL`, `TRIPS_DEMO_ENABLED`.

## License and credits

The project started from an open-source hotel booking template and is distributed under the Mozilla Public License 2.0 (`LICENSE`). Hotel names and positions © OpenStreetMap contributors (ODbL); places from GeoNames (CC BY 4.0); photos from Wikimedia Commons with authors and licenses in `docs/seed-photo-credits.md` and `docs/egypt-photo-credits.md`.
