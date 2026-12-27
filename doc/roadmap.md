# Fume roadmap

Fume runs Probably suites from a prebuilt classpath and renders their event streams as a
live terminal board or a terse CI log. Today its journal of runs lives only in daemon
memory, results are never written to disk, and every renderer works from an in-memory
`Doc.Document`. This roadmap turns fume into a test *service*: one persisted, serializable
run record, and a family of surfaces over it (terminal, CI, LLM, static reports, browser,
MCP, git notes, attestations).

Phases are ordered foundations first: the run record and its persistence come before every
surface that reads it. Items within a phase are roughly independent unless they say
otherwise.

## Where things stand

- `src/client/fume_client.scala`: subcommands `run`, `list`, `install`, and a stubbed
  `watch`. Settings cascade flag → `fume.*` property → `FUME_*` environment variable →
  `.pyrocosm/fume/config.tel` (`Workspace`).
- `src/client/fume.Journal.scala`: in-memory, daemon-lifetime, last 64 runs. Not persisted.
- `fume.Model` → `fume.Documenting` → `fume.Doc.Document`: the fold of `probably.TestEvent`s
  and the derived report. `fume.Render` (TUI/terse) and `fume.Board` (a Pyrocosm interface shown by its terminal frontend, from the blocks `fume.Blocks` derives) are
  the only renderers. `fume.GithubActions` gives partial CI output.
- `fume.EventStream`: BinTEL frames with a schema fingerprint, so the raw event stream is
  already a versioned wire format worth persisting verbatim.
- Probably: `Axis`/`Spread`/`Spread2`, `Baseline`/`Anchor`, `Selection` (ids, globs,
  `kind:`, axis constraints, `--scale`), `Ci` detection, and coverage: `probably.Coverage`,
  which credits each test with the probes it reaches, and `probably.Instrumenter`, which
  recompiles classes from their TASTy with those probes.
- Probably diagnostics already emitted but only partly rendered: `capture`d values
  (`DetailCaptures`), structural expected/found diffs (`DetailCompare`), `Autopsy` contrast
  analysis, and stack traces (`DetailThrows`).
- Sedentary: `BenchmarkDevice` with `LocalhostDevice` and `NetworkDevice` (an SSH
  ControlMaster session; deploy, invoke and undeploy of a staged tree) for remote benchmark
  measurement. Specialised to benchmarks today.
- Soundness attestations: `etc/ci/attest.sh` builds an in-toto statement, signs it with
  `ssh-keygen -Y`, and stores it as a git note under `refs/notes/ci-attestation` keyed by a
  *filtered tree hash*. This is the "input sources → tree hash" idea, in shell.
- Reusable Soundness libraries: `perihelion` (HTTP and `Websocket`, as flame's web module
  uses), `honeycomb` (HTML), `savagery` (SVG), `octogenarian` (git notes, `revParse`,
  worktrees), `synesthesia` (MCP server), `jacinta` (JSON), TEL/BinTEL, `capricious`
  (random). Nothing yet for golden tests or property generators.

## Principles

1. **One run record.** Everything fume shows, stores, serves or signs derives from a single
   serializable `Run` value. Renderers never own data.
2. **Probably owns semantics, fume owns presentation and persistence.** New test kinds
   (golden, property, soak) are Probably features that emit new `TestEvent`s; fume folds
   and renders them.
3. **The raw event log is the source of truth.** Documents, charts, reports and notes are
   derived and can be regenerated from stored events.
4. **Every surface shares the CLI's selection and settings.** Web, MCP and reports take the
   same selection terms and `Setting`s as `fume run`.

## Phase 0: Foundations

- **0.1 Run record.** Define `fume.Run` (or promote `Journal.Run`): identity, timestamps,
  outcome, selection terms, *effective* settings with their sources, classpath entries with
  content digests, environment capture (JVM, OS, cores, load at start), per-suite
  `Doc.Document`s and totals. Derive TEL and JSON codecs; BinTEL for the event log.
- **0.2 Persist the journal.** *Landed (first cut):* `$XDG_STATE_HOME/fume/runs/<id>/`
  holding `run.tel`, `events/<n>.bintel` per suite and `captured/<n>.txt`; the daemon's
  `Journal` is a cache over the directory, surviving restarts; the `retention` setting; ids
  are the start time plus four hex digits. User-level rather than `.pyrocosm/fume/runs/`, so
  the daemon's MCP server, serving outside any invocation, finds every project's runs. Still
  to do: `fume runs` (list), `fume show <id|last>` (re-render a stored run) and
  `fume cancel <id>`.
- **0.3 Input sources and tree hash.** `input` entries in `config.tel` (globs, like
  `classpath`). Fume computes the git tree hash of exactly those paths (the filtered-tree
  scheme from `attest.sh`, via `octogenarian`), and records HEAD, a dirty flag and the tree
  hash in the run record. External dependencies are covered by the classpath digests
  recorded in 0.1: the classpath *is* the resolved closure of dependencies, so the pair
  (input tree, classpath digest) identifies a run's inputs fully.
- **0.4 Full execution configurability and user-defined commands.** Every variable of a
  run reachable from the cascade: per-kind defaults, JVM options and environment for forked
  suites, suite parallelism, per-test timeouts, random seed, retry/flaky policy, tags
  (`--tag nightly`). Suite parallelism needs the `System.out`/`err` swap in `EventStream` to
  become per-stream rather than global. A `command` block in `config.tel` names a set of flags, settings and
  selection terms, so `fume quick` or `fume nightly` runs it directly; built-in subcommands
  win on a name clash, and user commands appear in tab-completion and the manpage like
  built-ins. Add `fume config` to print effective settings and where each came from, and
  `fume commands` to list the defined ones.
  *Landed (selection):* the selection grammar is complete and tab-completable. Positional
  terms are Probably's (`id`, `moniker`, `jacinta/**`, `kind:bench`, `tag:slow`, `N=4,8`,
  `N=4..64`, `N=4..`, `N=..64`, `not:TERM`), and the flags `-k/--kind`, `-t/--tag`,
  `-a/--axis` and `-x/--exclude` lower to them. Tests carry typed tags (`test(m"…", n"slow")`),
  `fume list --axes` shows each test's tags and axes, `fume list --tags` counts the tags,
  and completion offers monikers — and, once something is typed, ids — as positional terms,
  scoped paths (`threads/0a48bc`) below a suite or a group, and, for `--axis`, the axes and
  values of the tests identified, from an index cached in the daemon per classpath.
- **0.5 Machine identity.** A `machine` block in configuration (name, capabilities such as
  `gpu`, `32-core`, `quiet`; defaulting to the hostname) identifies the host a run executes
  on. The identity is recorded in the run record, so notes and trends (3.1) compare like
  with like, and it is the basis of machine gating (3.4) and remote execution (5.4).
  *Landed (first cut):* `pyrocosm.Machine` declarations (`host`, `port`, `identity`, `token`,
  `capability`) read from fume's configuration and the shared
  `~/.config/pyrocosm/machines.tel`; every `Journal.Run` records the machine it ran on (the
  `--machine` name, or the local hostname). Still to do: the local machine's own `capability`
  words in the run record, and the hostname default for a machine block's name.

## Phase 1: Output modes and static reports

- **1.1 `--output` setting** (`tui | plain | ci | llm | json`), autodetected from
  `probably.Ci`, the `CLAUDECODE` variable and whether stdout is a tty; `FUME_OUTPUT` in
  the environment.
- **1.2 CI mode.** Extend `GithubActions` into a `Ci` renderer: annotations and groups for
  GitHub, equivalents for GitLab, a Markdown job summary to `GITHUB_STEP_SUMMARY`, JUnit
  XML for systems that ingest it, no live board, deterministic ordering.
- **1.3 LLM mode.** Compact, ANSI-free, failures first with `file:line` and captured
  values, stable test ids and the exact rerun command per failure, a token budget that
  truncates passes before failures, and a machine-readable trailer (`fume rerun --failed`
  id list).
- **1.4 Static reports.** `fume report <id|last> --format json|html|tel|markdown [--to path]`
  and `--report <path>` on `run`. HTML is a single self-contained file (honeycomb) sharing
  its renderer with the web UI; TEL is the canonical form; the JSON schema is documented.
- **1.5 Display controls** shared by all modes: `--failures-only`, `--quiet`, column
  choice, `--show-passed`.
- **1.6 Failure diagnostics.** Audit what Probably already emits (captured values via
  `capture`, structural `DetailCompare` diffs, `Autopsy` contrast analysis, `DetailThrows`
  stack traces) and make sure every output mode renders all of it, with source context
  around the failing line. Then add **expression breakdowns**: an inline macro on
  `assert`/`check` decomposes the predicate into its sub-expressions, so
  `x => x.foo || !x.bar` reports `x`, `x.foo`, `x.bar`, `!x.bar` and the whole; each is
  evaluated once, and short-circuited branches are marked as not evaluated. A new
  `DetailBreakdown(ref, rows)` event carries the tree; TUI, LLM and HTML render it indented.

## Phase 2: Web front-end

- **2.1 `fume serve`** (first cut done). Pyrocosm's `WebFrontend`, hosted by the daemon on
  `--port` (default 8090), serves a `Dashboard` interface: the journal's active and completed
  runs as navigation, the chosen run as the main panel and its progress as status. A run
  started from any shell while the server is up registers its `Board` with `Server`, so the
  page tails the same `Live` cells the terminal board shows, pushed as patches over one
  WebSocket per tab; a finished run keeps its final blocks and totals in the registry.
  Still to do: an access token, replaying the persisted event log (3.x) rather than the
  daemon's memory, and per-tab selection (today every tab shares one selection).
- **2.2 Live SVG charts** (savagery) for multi-axis benchmarks and stress tests: numeric
  axes as line/area with confidence bands, discrete axes as grouped bars, stress as
  throughput and p50/p90/p99 against concurrency, updating as `BenchmarkRecorded` and
  `StrainRecorded` arrive. The same charts embed in HTML reports.
- **2.3 Coverage view.** Per-file source with covered and uncovered junctures highlighted,
  a package/file summary tree, and a trend against earlier runs (see 3.1).
- **2.4 Run comparison.** Two runs side by side: benchmark deltas against `Anchor`
  baselines, new and removed tests, regressions flagged.
- **2.5 Golden review** (depends on 4.1): show expected against actual renderings, accept
  or reject.

## Phase 3: History, git notes and attestations

- **3.1 Git notes.** `fume notes write [<id>]` stores the run's summary (benchmarks,
  stress, totals, coverage figures) under `refs/notes/fume`, keyed by the input tree hash
  *and* the commit; `fume notes read <range>` reads them back; `fume trend <test-id>`
  renders an SVG chart or terminal sparkline over the commit history. `notes` settings
  choose the ref and whether `run` writes automatically (for example on CI or under
  `--tag nightly`).
- **3.2 Attestations by fume.** `fume attest` produces the in-toto statement natively:
  subject = input tree hash plus classpath digests; predicate = the run record's digest,
  outcome, commands and tooling; signed with the user's SSH key (or an enigmatic-backed
  signer) and stored under `refs/notes/ci-attestation`. `fume verify` checks one.
  Soundness's `attest.sh` then reduces to `fume attest`.
- **3.3 Regression gates.** `regression 5%`-style settings compare the current run to the
  nearest note on the input tree's ancestry (from the same machine, per 0.5) and fail the
  run on a benchmark or coverage regression beyond the threshold.
- **3.4 Machine-gated tests.** A test declares requirements (`requires gpu`,
  `requires quiet`) matched against the running machine's capabilities from 0.5. Unmet
  requirements yield a distinct "not run here" outcome rather than a skip or failure, a
  `machine:` selection term filters explicitly, and with remote execution (5.4) fume routes
  gated tests to a machine that satisfies them.
- **3.5 SVG badges.** Generated with savagery from notes and the latest run: pass state,
  coverage, a benchmark headline with an embedded sparkline of its trend; light and dark
  variants, gradient and glow styling so they look distinctive. Served by `fume serve`,
  written by `fume badge`, and embeddable in READMEs.

## Phase 4: New test kinds (Probably work, rendered by fume)

- **4.1 Golden tests.** A `golden` kind whose result must be *serializable* (TEL via
  derivation) and *renderable* (text and HTML typeclasses). Expected values live in the
  repository under a configurable `golden` directory keyed by test id; outcomes are match,
  mismatch or new. `--accept-golden` accepts in batch; `fume golden review` walks
  mismatches in the TUI; the web UI does the same (2.5). New event:
  `GoldenRecorded(ref, expected, actual, status)`.
- **4.2 Property-based tests.** A generator typeclass (`Arbitrary`-style, built on
  capricious) with shrinking and a recorded seed, so any failure replays exactly.
  Properties are represented as tests *over an emergent axis* (`case` or `seed`), reusing
  the existing `Axis`/`Spread` machinery for selection, coordinates, tables and charts;
  classification labels become a second discrete axis, giving distribution tables for free.
- **4.3 Coverage integration.** Begun: `--coverage <class or source file>` recompiles the
  code it names from its TASTy with probes, and records which test reaches which probe, with
  a terminal report and a `coverage.tsv` beside the run (see the readme). Still to do: the
  record in the MCP server's answers and on the dashboard, by line and by test; thresholds
  which fail the run; coverage of a `--fork`ed or remote run, whose record has to travel in
  the event stream; and an LCOV export.
- **4.4 Soak tests.** A `soak` kind runs a workload for a long, budgeted duration with a
  health probe, recording every failure and recovery as a timestamped event. From the
  timeline fume derives MTTF, MTBF, MTTR, availability and failure rate with confidence
  intervals, renders a timeline chart (live in the web UI), stores the figures in notes for
  trends, and fits the duration under `--target` like benchmarks. Soaks are natural
  candidates for remote execution (5.4) and machine gating (3.4).

## Phase 5: Integration surfaces

- **5.1 MCP server.** *Landed (first cut):* the daemon serves synesthesia's streamable HTTP
  transport (synesthesia has no stdio transport) on `mcp-port` from its start, through
  Pyrocosm's `McpService`, which the hub finds and answers for at its one `/mcp`; `fume mcp`
  says where; and the dashboard mounts the same server at `/mcp`. Query tools — `runs`,
  `runsIn`, `run`, `results`, `suiteResults`, `test`, `benchmarks`, `failures`, `captured`,
  `processes`, `suites`, `tests` — answer with the `fume.Api` types, whose derived JSON Schema
  `fume://schema` serves; `fume://docs` and `fume://runs/latest` too. No optional parameters
  until synesthesia supports them (propensive/soundness#2187). `launch` starts a run from
  the daemon, marked with the MCP logo, and `cancel` aborts it. Still to do: `rerun_failed`,
  `report`, `golden_accept`, `trend`, and progress notifications while a run is in flight.
- **5.2 `watch`.** Implement the existing stub over the classpath jars, with the web UI and
  MCP receiving each rerun as a new job.
- **5.3 Change-driven selection.** `--changed` selects suites whose inputs differ from the
  last attested tree (uses 0.3 and 3.1).
- **5.4 Remote execution.** *Landed (first cut):* `--machine <name>` sends the selection to a
  fume daemon listening on another machine (`fume listen`, or `listen` in its config), over
  TLS with the worker's self-signed certificate pinned by fingerprint and a shared token. The
  machine is one of the swarm's — found by what its node advertises, and named as `fume swarm
  join` recorded it — or, failing that, one declared by hand in a `machine` block. The
  classpath is shipped content-addressed (a directory bundled into a jar first) to the
  worker's blob store under `$XDG_CACHE_HOME/pyrocosm/blobs`, so only entries it lacks
  travel; the worker runs each suite through `EventStream.frames` with a forwarding sink and
  relays the raw Probably frames, which the controller checks against its own fingerprint and
  folds into the same model, board, journal and dashboard as a local run. The machines, TLS
  identity, handshake, framed channel and blob store live in Pyrocosm (`pyrocosm-remote`), so
  Fury shares them. Still to do: shipping fixture files (`input`, 0.3), more than one run at a
  time per worker, `list --machine` and `watch --machine`, caching directory digests by
  mtime, a run sent to a machine which joined this one (it granted no token), routing by
  advertised load,
  retention for the blob store, and TEL acceptance so the relay schema can evolve compatibly.
  Sharding (below) and machine-gated routing (3.4) build on this.
- **5.5 Notifications.** Desktop first: native notifiers on macOS and Linux, plus the
  terminal OSC 9/777 escape so a notification reaches the user's desktop even when fume
  runs over SSH. Then phone and watch, as an experiment: Web Push from `fume serve` to the
  browser UI installed as a PWA (a watch mirrors the phone), with a relay such as ntfy as
  the simpler fallback. Configurable per command (`notify on-failure`,
  `notify on-finish`) so a long soak or remote run reports back without the user watching.

## Further candidates

- Flaky-test detection: retry policy, a quarantine list in `config.tel`, flakiness surfaced
  in the run record and trend charts.
- Hang detection and per-test timeouts with a stack dump in the event stream.
- Daemon lifecycle commands: `fume status`, `fume jobs`, `fume cancel`, `fume clean`.
- Benchmark stability score from environment capture (load, CPU frequency, JVM flags) so
  unstable measurements are marked before they enter notes.
- Sharding: split a selection across machines by suite or by axis value (on 5.4), merging
  run records afterwards.
- Localhost-only binding and a token for `fume serve`; no remote exposure by default.
- Rerun-until-fails and `--repeat n` for chasing intermittent failures, feeding flakiness.

## Soundness support needed

- Probably: `golden` and `soak` kinds and their events; the expression-breakdown macro and
  `DetailBreakdown` event; a generator typeclass, shrinking and seed events; emergent-axis
  coordinates for property cases; `requires` declarations for machine gating; a coverage
  event, for a run whose suites are not in the host's JVM;
  optional `TestEvent` additions (timeouts, flakiness, environment).
- Sedentary: `NetworkDevice`, `NetworkDevice.Session` and `NetworkDeviceSessional` are
  superseded by `fume --machine` (a suite declaring `LocalhostDevice` stages and measures on the
  worker); deprecate them, and make `LocalhostDevice` the default `given`.
- `octogenarian`: tree hashing of a filtered path set (`ls-files`/`mktree` equivalents).
- `synesthesia`, `perihelion`, `savagery`: confirm the APIs fume needs are published in the
  local release bundles.
