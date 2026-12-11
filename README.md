# DONA Unofficial App

> The unofficial app for [DONA](https://dona.life) home systems. Made independently,
> not affiliated with WinWel.

A native Android app that replaces the **WinWel DONA** home-automation app for the
existing physical hub ("DPU") already installed in the house it was built for. The
vendor is discontinuing the original app; this project exists so the owner doesn't
lose the ability to control their own hardware.

It talks **directly to the hub on the local network (or via DDNS)** using a protocol
recovered by reverse-engineering the original APK. There is no vendor cloud, no
account, and no telemetry involved.

## What it does

- Discovers the hub on the LAN (UDP broadcast) and lets you register it as a "House"
  (name, local IP, optional DDNS address, credentials).
- Logs in and keeps a live WebSocket session to the hub.
- Lists rooms and every device the hub reports (lights, dimmers, shutters, outlets,
  locks/sirens/chimes, and read-only sensors), with live updates when a physical
  switch or sensor changes state.
- Lets you control switches, dimmers and shutters, and fire momentary
  outputs (locks, sirens, chimes). Blinds limited so they never close or open all
  the way are learned from use: once one stops short of an end, that position
  reads as fully closed (or open) from then on.
- Lists and triggers "Scenarios" (scenes/ambiences).
- **Asks before acting from far away.** When a house is added, the app asks whether
  you're there and, if so, saves its location (which also asks for the phone's location
  permission). With both allowed, any tap that would control a device or run/stop a
  scenario from more than 1 km away asks for confirmation first, naming what was
  tapped, so a pocket tap can't open the garage door from across town. Once you say yes
  (to that dialog, or to running a scenario while it warns how far away you are), the
  app takes you at your word for that house until it leaves the foreground; switching
  away, locking the phone or closing the app makes the next far tap ask again (rotating
  the screen doesn't). Stopping
  a blind or turning a garage door around that the app just set moving doesn't ask.
  Without a saved location or location access, taps go straight through as before. The
  location can be set, updated or removed at any time by editing the house.
- **App based automations**, which the phone runs rather than the hub, because the
  hub can't know where the phone is: when you arrive at or leave a place (a circle of
  100 m to 5 km, using Google Play services geofencing), at sunrise or sunset (with an
  offset, worked out on the phone), at a time of day on chosen days, or when the phone
  joins or leaves a Wi-Fi network. Each one can also have any number of conditions,
  all of which must hold for it to run: a time window, dark or daylight, today being (or
  not being) a public holiday, the weather at the house, being at or away from home,
  being on a Wi-Fi network or not, and the state of hub devices (a light on or off, a
  dimmer or blind at or above/below a level, a sensor active, a reading above/below a
  value). A device condition can cover several devices of a kind at once, chosen from a
  list grouped by room, and hold when any one of them is in that state or only when
  every one is ("any of the bedroom blinds is open"). Device states are read from the
  hub once the phone has signed in for the run; if a condition doesn't hold, nothing is
  sent and no notification is shown. Each one runs hub scenes and/or switches lights and
  sockets, sets dimmers, and opens, closes or positions blinds and garage doors; several
  devices of a kind can be given the same command in one go. They work with the app
  closed: the phone signs in to the hub just for the run (or uses the app's session if
  it's open on that house) and shows a quiet notification afterwards.
  - *Ask me first.* An automation can ask instead of acting: once it's set off and its
    conditions hold, the phone shows a notification with "Yes, run it" and "Not now",
    and the actions are only sent on a yes (which, on a locked phone, needs unlocking
    first). The conditions are checked before asking, so it doesn't ask when there's
    nothing to do; an unanswered question goes away after 6 hours. The question goes to
    the phone the automation lives on: there is no server to push it to anyone else.
    Without notification permission it can't ask, so it never runs.
  - *Public holidays* are worked out on the phone (`PublicHolidays` in `core:domain`):
    Portugal's thirteen national holidays, the Easter-based ones included, optionally
    Carnival Tuesday, plus any yearly dates of your own for a town's holiday. Nothing is
    downloaded, so a holiday the law adds or drops needs an app update.
  - *The weather* (cloud cover, sunlight strength, temperature, rain, wind) comes from
    [Open-Meteo](https://open-meteo.com)'s free forecast API, asked for the house's
    location rounded to two decimal places (about a kilometre) each time an automation
    with a weather condition is set off. It's the only thing the app asks an outside
    service about the house, and it's there for when a house's own light or weather
    sensor can't be trusted; "dark or daylight" needs neither, being sunrise and sunset
    calculated from the house's coordinates. If the weather can't be fetched the run is
    retried and then reported as failed, rather than guessed at. The reply's parsing is
    tested against Open-Meteo's documented format, not yet against a captured reply.

  They need location "all the time"
  for location and Wi-Fi triggers or conditions, and work best with "Alarms & reminders"
  allowed for sun and time triggers. A Wi-Fi disconnect only counts after two minutes off the network, and
  with the app closed Android can take up to 15 minutes to let it notice.

**Not implemented, on purpose:** alarms (arm/disarm panel), camera surveillance, the
video door intercom, and the "external app" delegation the original app used for sound
systems. The protocol notes below still document what the original app did for those,
in case that decision is revisited later.

## Protocol

Full write-up, with file:line citations against the decompiled original app and an
explicit confidence rating for every claim, lives in [`docs/PROTOCOL.md`](docs/PROTOCOL.md).
The short version:

- **Discovery:** UDP broadcast of the ASCII string `domobroadcast` to
  `255.255.255.255` on ports `7777` and `7778`; replies are a small JSON object with
  the hub's MAC/IP/serial/firmware.
- **Everything else** (login, reading devices/rooms/scenes, sending commands, live
  state pushes) is a single persistent **WebSocket** to `ws(s)://<host>/ws/`, carrying
  a custom JSON-RPC-ish protocol the original app calls `domotalk`:
  `{"verb": "read"|"create"|"update"|"delete"|"action", "subject": "...", "options": {...}}`.
- **Auth:** `read user` to resolve a username to a numeric id client-side, then
  `create session` with that id and an **MD5** hash of the password (no salt — a
  property of the hub's own protocol, not a choice made here). The resulting token is
  attached to every subsequent request.
- **Commands:** turning a device on/off, opening a shutter, or running a scene all go
  through `{"verb":"action","subject":"<type>","options":{"object": <full device JSON>, "action": N, "percentage"?: N}}`
  — the hub expects the complete device object back with the changed field(s) updated,
  not a delta.

Several details (the exact live-push envelope, whether `filters` belongs at the top
level or inside `options`) could not be recovered from static analysis alone and are
flagged `UNCONFIRMED` in the protocol doc — they're implemented as a best-effort
reconstruction and should be double-checked against the real hub's traffic if
something doesn't work.

## Voice control (Google Home)

This app itself has no server and can't be reached by Google Home directly.
[`homeassistant/`](homeassistant/) has a Home Assistant custom integration
that talks to the same hub over the same `domotalk` protocol, so that
Home Assistant's existing Google Assistant support can expose your devices
and scenarios for voice control — see [`homeassistant/README.md`](homeassistant/README.md)
for setup.

### A note on security

This client deliberately reproduces two properties of the *original* app's protocol,
because breaking wire compatibility would mean it can't talk to the existing hub at
all:

- Passwords are hashed with unsalted MD5 before being sent (`core/data/.../PasswordHasher.kt`).
- A `wss://` (secure) connection accepts the hub's certificate without validating it —
  the original app does the same, because the hub typically serves a self-signed
  certificate on the LAN (`core/network/.../TrustAllCerts.kt`).

Neither of these is a choice this project is making for its own sake; they're
constraints imposed by the hardware. Both are isolated to the smallest possible scope
and documented at their definition site.

## Getting started

1. Open the project root in Android Studio (Ladybug or newer) and let it sync — the
   Gradle wrapper (`./gradlew`) will fetch the exact Gradle/AGP/Kotlin versions
   pinned in `gradle/wrapper/gradle-wrapper.properties` and `gradle/libs.versions.toml`.
   Gradle 8.7 needs a JDK between 8 and 21 to *run* Gradle itself — if Android
   Studio reports an "Incompatible Gradle JVM version" (e.g. it picked JDK 22+ by
   default), set **Settings → Build, Execution, Deployment → Build Tools → Gradle →
   Gradle JDK** to JDK 17 or 21.
2. Build/run the `app` module on a device or emulator **on the same network as the
   hub** (LAN discovery needs real UDP broadcast, which doesn't work from most
   emulator NAT configurations — use a physical device, or an emulator configured
   with bridged networking, for the discovery flow).
3. On first launch: **Add a house** → either let it scan the network and tap the
   discovered hub to fill in the IP, or type in the local IP / DDNS address by hand →
   enter the same username/password you used in the original DONA app. If you're at the
   house, let it save the house's location too (see "Asks before acting from far away"
   above); you can skip it and set it later from the house's editor.

No backend, API keys, or `google-services.json` are needed — this app does not use
Firebase/FCM (the original app's push notifications depend on the vendor's cloud
relay, which this project has no access to and does not attempt to replicate).

### Building from the command line

```bash
./gradlew assembleDebug        # build a debug APK
./gradlew testDebugUnitTest    # run unit tests
./gradlew koverHtmlReport      # coverage report -> build/reports/kover/html/index.html
./gradlew ktlintCheck lintDebug
```

## Project structure & conventions

See [`AGENTS.md`](AGENTS.md) for the module map, architecture rules, and testing/lint
conventions this codebase follows.

## Continuous integration

Every pull request runs four independent jobs in parallel (`.github/workflows/android-ci.yml`):
compile, unit tests, code coverage, and lint.
