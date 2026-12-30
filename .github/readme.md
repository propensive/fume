# Fume

__Fume__ is the test runner for the [Soundness](https://soundness.dev/) ecosystem. It runs
[Probably](https://soundness.dev/probably/) tests and Sedentary benchmarks from a _prebuilt_
classpath — something else does the compiling — and it discovers suites exclusively through the
`META-INF/services/probably.Suite` index which the beneficence compiler plugin writes into every
jar it compiles.

Fume runs as an [Ethereal](https://soundness.dev/ethereal/) daemon, so invocations after the
first are fast, and uses [Exoskeleton](https://soundness.dev/exoskeleton/) for its command line,
tab-completions and manpage. It is a [Pyrocosm](https://github.com/propensive/pyrocosm) tool,
so the subcommands and configuration files every Pyrocosm tool shares are fume's too.

## Usage

```sh
fume run -c out.jar                     # run everything on the classpath
fume -c out.jar                         # the same: running is what a bare `fume` does
fume run -c out.jar --bench             # only benchmarks
fume run -c out.jar json/* 'N<=64'      # a path glob and an axis constraint
fume list -c out.jar                    # enumerate tests without running them
fume list -c out.jar --scan             # enumerate them by running each suite's body
fume watch -c out.jar                   # rerun whenever the jar changes
fume serve                              # serve the dashboard of runs, in the background
fume serve stop                         # stop serving it
fume mcp                                # say where the MCP server agents query about runs is served
fume run -c out.jar --coverage my.Class # record which tests reach that class's code
fume run -c out.jar --machine laptop    # run the selection on another machine's fume
fume run --program suites.js            # run a program's suites, where there is no JVM
fume listen                             # accept runs sent from other machines until Ctrl+C
fume hub invite                         # admit another machine to this one's swarm
fume install                            # install tab-completions and the manpage
fume about                              # fume's version, and the daemon serving it
fume --version                          # the version alone
fume quit                               # stop the daemon, and any dashboard it serves
```

Running is what `fume` does when it is given no subcommand, so a bare `fume` runs the
classpath its configuration names, and a command line which begins with an option is `run`'s:
`fume -c out.jar --bench` is `fume run -c out.jar --bench`. An option a subcommand does not take
is refused, with status 2, rather than ignored, and so is a first word which is no subcommand;
`fume help`, `fume --help` and `fume <subcommand> --help` say what there is.

What was asked for is printed on standard output: the report of a run and its count of suites
which passed, the lines of `fume list`, a record of coverage. What fume says about the run is
printed on standard error: its progress, a failure after its code (`↯/f.31.3 no test suites
were found on the classpath`), and a command line it did not understand. So `fume run >
report.txt` keeps the report and still shows the progress.

The report is printed as every Pyrocosm tool prints one. On a terminal it is drawn in colour, and
each failed test stands after the table of results with what it recorded beneath it. Piped, or
run by an agent, it is the same table without colour, and each failed test is also a line on
standard error which an editor can follow, `<file>:12: error: <test> (<hash>) <what was
observed>`; under `GITHUB_ACTIONS=true` each is an `::error file=…,line=…::` annotation
besides. A run ends with its verdict, `PASS` or `FAIL`, and its counts in one sentence, which is
the same however the report is printed: `2 passed, 0 failed, 0 aspire-passed, 0 aspire-failed, 2
total`.

`--max-load` holds a run back until the load average has fallen, and says so on standard error
before its board opens: `waiting for the load average to fall below 2.00`. Ctrl+C ends the wait,
with status 130.

Fume ends with status 0 when every suite passed, and otherwise with one of these:

| Status | Meaning |
|---|---|
| 1 | one or more tests failed |
| 2 | the command line was not understood |
| 3 | no `--classpath` was specified, or an entry was unreadable |
| 11 | the machine named by `--machine` is neither on the swarm nor declared |
| 12 | `fume listen` could not create this machine's identity |
| 15 | the subcommand is not implemented yet (`watch`) |
| 18 | the command failed unexpectedly |
| 32 | no test suites were found on the classpath |
| 33 | the run did not finish within its `--timeout` |
| 34 | the code named by `--coverage` could not be covered |
| 130 | the run was interrupted with Ctrl+C, or its board was left before it finished |

Statuses 1 to 31, and 130, are the same in every Pyrocosm tool; 32 and above are fume's own. A
run stopped with Ctrl+C prints its partial report, and ends with 130 whatever its tests had made
of themselves by then.

The non-flag arguments to `run`, `list` and `watch` are selection terms — 6-hex-digit
test ids, monikers, name/path globs, and axis constraints (`parser=jacinta,merino`, `N=4..64`,
`'N<32'`) — forwarded to each suite, which reads them as Probably does. Note that the `<`/`>`
constraint forms must be quoted in a shell; the `=` forms need no quoting. Test kinds are
restricted with the `--test`, `--bench`, `--stress` and `--profile` switches, which union when
combined, and tags with `--tag`.

A term may also be a *scoped path*: the monikers and ids on the way to a test or a group,
`/`-separated, with the groups nobody named left out. For a suite `Suite("threads", m"Parasite
tests")`, `threads/0a48bc` is the test `0a48bc` within it, however deeply it is nested, and
`threads/errors` a group whose moniker is `errors`. Fume resolves such a path, by the
classpath's index of tests, to the ids it leads to, and it is those the suites receive.

Tab-completion of a term shows as little as will do. With nothing typed, it offers the
*monikers* alone — the names somebody chose, which for most classpaths are those of a few
suites. Once something is typed, it also offers the ids which begin with it: a suite's derived
id (`honeycomb-tests`) and the hex id of a test or a group. After a scope (`threads/`), it
offers what is below: the monikers, and the hex ids of the tests which have none. Each is
described by the names leading to it, joined by `→`, starting below whatever scope is already
typed: `Parasite tests → Pooled supervisor → Task error handling → Awaiting a cancelled task
raises Cancelled` for `0a48bc`, and `Pooled supervisor → …` for `threads/0a48bc`.

Single-valued options such as `--classpath` and `--fail-fast` are Exoskeleton `Setting`s, read
from a cascade of sources in priority order: the command-line flag, a `fume.`-prefixed system
property, a `FUME_`-prefixed environment variable (`FUME_CLASSPATH=…`), the project's
configuration file, and finally the user's.

Each run also records what launched it: `CODEX_SANDBOX=1` in the environment marks a run as
Codex's and `CLAUDECODE=1` as Claude Code's, a run launched through the MCP server is an MCP
client's, and any other invocation is taken to be a human's.

The dashboard lists the runs by name — the directory each was invoked from — each with one
mark for how it stands: in flight, passed, failed, or stopped short. Beneath the name, smaller,
is the rest: when it started; how many tests passed, or how many of them failed; the agent or
the protocol which launched it, with its icon, if a human did not; and the machine it ran on,
if that is not this one.

## Listing without running

A classpath built with a recent Probably carries, beside the index of its suites, an index of
its tests: the beneficence plugin writes `META-INF/probably/tests/<source>` for every source
file, from the typed trees it compiles, recording which suite each test is declared for, the
groups it is within, and its kind, moniker, tags and declaration site. A suite is recorded with
its title and its id — given, as in `Suite("html", m"Honeycomb Tests")`, or derived from the
title, `honeycomb-tests` — and the id is a selection term like any other: `fume run html` runs
that suite, and `html/**` is a path within it. Fume reads that index, as text, for `fume
list` and for tab-completion of monikers, ids and tags, so neither runs anything:
a suite which starts a server or reads a corpus before declaring its tests does not do so
because a shell asked for completions.

The alternative, which fume used before and still uses for a classpath with no index, is to
run each suite with every test skipped. That executes every statement *around* the tests, and
is as slow, and has the same effects, as those statements. It remains the only way to learn
three things the source does not state, and fume does it exactly when one of them is asked for:

 - a test's axes and their values: `fume list --axes`, and completing an `<axis>=` term, run
   the suites concerned (for completion, only those declaring a spread or stress test among
   the tests the other terms identify);
 - what a `--target` budget prices: each timed test's expected duration;
 - tests which only exist at runtime — those declared in an `impromptu` block, and the full
   names of tests whose names are computed, which the index holds with a `*` for each computed
   part and which `fume list` shows without an id: `fume list --scan` runs the suites to list
   them, and says so when the index has such places.

Selection terms apply to an indexed listing as they do to a run, with one difference: an axis
constraint admits every test, since which cells a test has is not in the index.

A run reads the index too, to decide which suites to invoke at all. Probably never skips a
suite: given a selection, every suite's body runs in full — everything around its tests, every
`check`, every suite it invokes — and only the assertions the selection does not admit are
skipped. So a selection naming one test would run the body of every suite on the classpath for
the sake of one. Instead fume invokes only the suites the index cannot rule out: a suite whose
tests, or whose called methods' or invoked suites' tests, the terms could admit; a suite with an
`impromptu` block, which may declare anything; and a suite the index does not cover. A test
whose name is computed is ruled out only by what the index does know of it: its kind and tags,
its monikers, and the fixed text around the holes in its name — so `json/**` rules it out when
its suite is `html`, and `case*` does not, while a hex id could be its own and always reaches
it. A suite invoked from another suite's body which is an entry point of its
own (the beneficence plugin registers every `object` extending `Suite`) is run on its own when a
term names its tests, rather than through the suite invoking it. A run with no selection terms
invokes every suite, as it always did, and `fume run` says when it reaches fewer suites than
the classpath has.

## Coverage

`--coverage` names code whose coverage a run records, by its classes or by its source files. It
may be repeated, and goes with the usual selection:

```sh
fume run -c out.jar --coverage mypackage.MyClass       # a class, and its companion
fume run -c out.jar --coverage mypackage               # a package, and the packages within it
fume run -c out.jar --coverage 'mypackage.*'           # the classes of the package alone
fume run -c out.jar --coverage 'mypackage.My*'         # a glob over class names
fume run -c out.jar --coverage src/core/mypackage.MyClass.scala json/*
fume run -c out.jar --coverage src/core                # every source file below a directory
fume run -c out.jar --coverage 'src/**/*.scala'        # a glob over source paths
```

A term with a `/` in it, or ending `.scala`, names source files; any other names classes.

 - A class is named in full, `mypackage.MyClass`, and is the class and its companion object
   together — whatever its source file's TASTy defines. A name nothing has, but which others
   begin with, is a package: `mypackage` is every class in it and in the packages within it. In
   a glob, `*` and `?` stay within a package and `**` does not, so `'mypackage.*'` is the
   package's own classes, `'mypackage.**'` those of the packages within it too, and `'**.Json*'`
   every class so named, wherever it is.
 - A source file is named as the classpath records it: each class's TASTy holds the path of its
   source, relative to wherever its build was rooted (`lib/mylib/src/core/mypackage.MyClass.scala`,
   say, or an absolute path if the build had no root). So a file is named by as much of the end
   of that path as tells it apart, a directory (`src/core`, `lib/mylib`) is every file below it,
   and a glob (`'lib/mylib/**/*.scala'`) is matched against the path, or the end of it. The
   files need not exist where fume runs: nothing reads them.

A glob must be quoted, or the shell will expand it against the working directory — into several
words, of which `--coverage` takes the first. A term which matches nothing fails the run before
anything is run.

The operand tab-completes a level at a time, as a path does, from the classes and the sources
the classpath holds: `--coverage my⇥` offers the packages and classes beginning `my`, a package
with how many classes it has and a class with its source file; after `mypackage.`, what is in
the package; and after a `/`, the directories and source files below, each file with the classes
compiled from it.

Nothing is compiled specially beforehand. Fume finds the TASTy the classpath holds for that
code and recompiles it — the same compiler, from the trees the compiler itself wrote — with a
probe at every method's entry and at every branch: each side of an `if`, each `case`, each
`catch`, a loop's body, and the right operand of `&&` and `||`. The recompiled classes go ahead
of the originals on the run's classpath, in a cache (`$XDG_CACHE_HOME/fume/coverage`) which is
reused for as long as the code, the compiler and the options are the same; a probe is an
increment of a counter in an array the method fetches once, and each thread counts in arrays of
its own, so a covered run is about as fast as any other, and no count is lost to a race.

What a run records is **which test reached which probe, and how many times**. Probably credits
a test with whatever its own thread does while its body runs, and with whatever the threads it
starts do, and those they start. After the report of how each test fared comes, for each source file, how many of its
probes the tests reached, the places none of them did, and the tests which reached the most; the
whole record — every probe, and the probes each test reached with the number of times it reached
each — is kept beside the run, as `coverage.tsv` in its directory.

Some things follow from how it is done:

 - the classpath's Probably must be recent enough to have `probably.Coverage` (Soundness 0.76.0),
   and the code must have been compiled by the very compiler fume itself is built with: a
   recompilation has to link against classes which were not recompiled, so fume refuses
   another compiler's TASTy rather than guess;
 - the recompilation needs the options which shaped the original's generated code. Those
   Soundness compiles with are built in; anything further goes in `coverage-options` (or
   `--coverage-options`), space-separated — `-Yno-predef -Yimports:java.lang,proscenium`, say;
 - an `inline` method's body is covered only where it is written, not where it is expanded: a
   call from code which is not itself covered runs an expansion with no probes in it;
 - what a thread reaches when no test owns it — a pool's thread, started before the test which
   uses it, or one which outlives its test — is counted for the file, as reached "only outside
   any test", and credited to no test, as is whatever a suite does between its tests;
 - a class's initializer is credited to whichever test first causes it to run;
 - coverage is read from the suites' own classloader, so it is not recorded with `--fork` or
   `--machine`.

## Configuration files

A project configures fume with a [TEL](https://soundness.dev/tel/) document at
`.pyrocosm/fume/config.tel`, where the `.pyrocosm` directory sits in the project root (typically
alongside `.git`) and holds one subdirectory per tool; fume finds the file from the current
directory or any ancestor, so it can be invoked from anywhere inside the project. A user's own
defaults, for every project, go in `~/.config/fume/config.tel` (or
`$XDG_CONFIG_HOME/fume/config.tel`), which the project's file overrides. Because fume is a
daemon, the parsed files are cached, but their timestamps and sizes are checked on every
invocation, so edits take effect immediately.

The schema is exactly fume's set of `Setting`s: each setting's camelCase name is a kebab-case
TEL keyword. A keyword's atom is the setting's value; a bare keyword means `true`; a repeated
keyword is a list, one entry to a line (used for multi-entry classpaths). For example:

```
tel 1.0

classpath out/tests.jar
classpath out/util.jar
fail-fast
```

A relative `classpath` entry means a different place by where it is written. In a configuration
file it is resolved against the project's root, the directory which holds `.pyrocosm`, so the
file above names the same two jars wherever in the project fume is run. On the command line, in
`FUME_CLASSPATH` or in the `fume.classpath` property, it is resolved against the directory the
command is run in, as a shell would resolve it. One source gives the whole classpath: `-c`
replaces what a file configures, and the project's file what the user's does.

A run can be given a deadline with `timeout` (or `--timeout`), in the same forms as `--target`:
seconds when bare (`90`), or suffixed (`45s`, `15m`, `2h`). It bounds the whole run, from its
start to its report. When it passes, the run stops as Ctrl+C would stop it: the suite in progress
is cancelled (a `--fork`ed suite's JVM is killed), the partial report renders, and the run is
recorded as `timed-out` and exits with status 33. A suite on a classpath too old to stream events
runs through `Suite#invoke`, which cannot be interrupted safely, so the deadline takes effect when
it returns.

A missing file is fine (fume needs no configuration), and a file that fails to parse is treated
as absent rather than aborting the command.

Some keywords are read by the daemon itself rather than by a subcommand: a bare `serve` asks the
daemon to serve the dashboard from the moment it starts, for as long as it lives, without a
`fume serve` ever being run — so `serve` in `~/.config/fume/config.tel` keeps a dashboard at
`http://localhost:8090/fume/` whenever fume is in use. That address is the machine's Pyrocosm
hub, which serves every Pyrocosm tool's front-end under one origin; `port` serves the dashboard
on a port of its own as well. The MCP server needs no keyword: the daemon serves it from its
start, through the same hub, and on a port of its own where `mcp-port` names one. `fume quit`
stops them all.

### Tests over several axes

A test over two or more axes — a benchmark of `parser` against `N`, say — is shown in the
dashboard as a grid, and a benchmark as grouped bars above it. Its axes, in order, have two
roles: the last is the *series* — the grid's columns, and the bars within a group, one colour
to a value — and the others are the *categories* — the grid's rows, and the bar groups, the
first axis varying slowest. A test is first laid out as it declares its axes.

Beside each such test is a button, ⟳, with the layout it has now (`N × parser`: rows ×
columns). A press turns that test, in that run, and nothing else: the first axis moves to the
end, so each axis is the series in its turn, and as many presses as the test has axes bring
it back to where it began. With two axes a press swaps them; with three, the layouts are
`a, b × c`, `b, c × a` and `c, a × b`. A turn works on a run in flight and on a finished one,
and lasts for as long as the daemon remembers the run.

Whether a test has the button follows from what is drawn, not from its axes' domains. A grid
and a bar chart take any axis as categories — a numeric axis is its values in order, a discrete
one its values as declared — so every test over two or more axes can be turned, whichever kinds
of axis it has. A test over one axis has one layout, and no button. Nor has a stress test: its
chart is lines over concurrency, a continuous measure which is not one of the test's axes, with
a line to each test, so its roles are fixed. The terminal's report is always as declared.

## Runs are kept

Every run is persisted as it happens, under `$XDG_STATE_HOME/fume/runs/<id>/`
(`~/.local/state/fume/runs/`): `run.tel` records who ran what, where and when, and how each
suite fared, rewritten as the run progresses; `events/<n>.bintel` holds each suite's event
frames verbatim, exactly as the suite streamed them; and `captured/<n>.txt` holds whatever a
suite printed outside its report. A run's id is the UTC time it started and four hex digits of
entropy — `20261007-143512-3f9a` — so ids sort by time and survive the daemon that made them:
the daemon's journal is loaded from the directory, and a run the daemon died in the middle of is
recorded as aborted. The `retention` setting (200 by default) is how many runs are kept; the
oldest beyond it are deleted as a new run starts.

The frames are the source of truth: a run's results are never stored as such, but replayed from
them through the same model a live run folds into, whenever they are asked for.

## Querying runs from an agent

The daemon is an [MCP](https://modelcontextprotocol.io/) server, built on Soundness's
synesthesia, which an agent queries about runs: it is served for as long as the daemon lives
by the machine's Pyrocosm hub, at `http://localhost:8090/mcp` (`fume mcp` says where), with
every other Pyrocosm tool's, so fume's tools are there as `fume_runs`, `fume_failures` and the
rest; and at `/mcp` under the dashboard's address whenever the dashboard serves. Claude Code
connects with:

```sh
claude mcp add --transport http fume http://localhost:8090/mcp
```

Its tools answer in JSON: `runs` and `runsIn` list runs; `run` describes one; `results`,
`suiteResults`, `test` and `benchmarks` give per-test results with every benchmark, stress and
profile record; `failures` gives each failing test's message, stack trace, captured values and
expected-against-found comparison; `captured` gives what a suite printed; `processes` gives the
daemon's processes — the services it serves, the runs in flight with the tests they are
executing, and any run it is working for another machine; and `suites` and `tests` list what a
classpath declares, from its static index, without running anything; and `launch` starts a run
of a classpath's suites, narrowed by selection terms, which the daemon runs as it would from a
shell and the other tools follow as it goes, until `cancel` aborts it. `cancel` calls off any run
in flight in the daemon, by its id, as Ctrl+C would. Beside them are the tools every Pyrocosm
daemon answers: `daemon`, for what it is and serves, and `jobs` and `job`, for the daemon's jobs,
among which every run in flight is one. `last` names the newest run wherever a run id is taken.
`--mcp-port`, or `mcp-port` in a configuration, gives the server a port of its own as well,
where it serves fume's tools alone, under their own names: `mcp-port 8092` keeps it at
`http://localhost:8092/mcp`, where earlier releases served it by default. The resources
`fume://schema` (the JSON Schema of every answer), `fume://docs` (the server's documentation,
also at [doc/mcp.md](/doc/mcp.md)) and
`fume://runs/latest` describe the rest.

No tool takes an optional parameter, because synesthesia lists every parameter as required and
cannot decode an absent one; its tool errors, resource MIME types and capture checking have
similar gaps, which [propensive/soundness#2187](https://github.com/propensive/soundness/issues/2187)
records, and fume designs around until they are addressed.

## Suites where there is no JVM

Scala.js, Scala Native and a WebAssembly component have no classpath: every suite is linked
into one program, and nothing in it can be found by its name. An APK's classes are run on a
device. For these, `--program` stands where `--classpath` would, and names the program:

```sh
fume run --program out/suites                    # an executable, such as Scala Native links
fume run --program out/suites.js                 # a script, run by node
fume run --program out/suites.wasm               # a WebAssembly component, run by wasmtime
fume run --program 'node --stack-size=4000 out/suites.js' json/*
fume run --program out/on-device.sh --platform android
```

One word is a file, run by whatever runs such a file. Several words are a command, run as it
is written, which is how a runtime is given options. A program on a device is run by a script:
`adb shell` gives its words to the device's shell as one line, which splits them again, so the
script quotes each argument it is given (`adb shell -T "CLASSPATH=… app_process / my.Main
$quoted"`), and `-T` keeps the frames as they were written and the status the program's.
`--platform` is the word the run is recorded with, and shown with on the dashboard (`native`,
`js`, `wasi`, `android`, or any other); without it, a `.js` file is `js`, a `.wasm` file `wasi`,
and anything else `native`.

Fume asks two things of the program, by the arguments it adds to the command:

 - `--suites` prints the name of each suite linked into it, one to a line;
 - `--frames <suite> <term>…` runs that suite with the selection, writing its events to
   standard output exactly as `probably.Standalone` does from a JVM: the schema's fingerprint,
   then a frame for each event as it happens (`probably.Streamer.stream`, given the suite
   itself). Whatever the suite prints must go to standard error.

Each suite is a process of its own, and its frames are read as they arrive, so the board and the
dashboard follow such a run test by test, and it is recorded, replayed and queried as any other
is. Some things differ from a run of a classpath:

 - a program has no index of tests, so every suite it names is run, each given the selection,
   and `fume list`, tab-completion of terms, `--coverage` and `--machine` do not apply to one;
 - a failed equality is contrasted, and its values shown as they would be written, but a
   failed predicate's intermediate values are not, since finding them recompiles the
   predicate, which needs the JVM;
 - stopping a run stops the process fume started. For a device, that is the script, and
   what `adb` started on the device runs on unless the script stops it when it is signalled.

## Running tests on another machine

A selection can be sent to another machine whose fume daemon is listening, with `--machine
<name>` — because that machine runs another operating system, say, or is faster. The local fume
(the *controller*) ships the classpath content-addressed — only the jars the other machine (the
*worker*) has not seen travel, and a directory of classes is bundled into a jar first — and the
worker runs the suites exactly as a local `fume run` would, relaying each suite's event frames
back verbatim. The controller's terminal board, report, journal and dashboard then show the run
as if it were local, labelled with the machine's name. Benchmark suites need no change:
Sedentary stages and measures on the worker, in a fresh measurement JVM per cell, as it does
locally. Tests that read fixture files by path will not find them on the worker in this first
version.

The machines a run can go to are those of the *swarm*, which every Pyrocosm tool's daemon is a
node of: `fume hub` lists them. Two machines are paired once, for every Pyrocosm tool, by an
invitation — `fume hub invite` on the worker prints one word, and `fume hub join <word>
laptop` on the controller records that machine as `laptop`, with its certificate fingerprint
and the token it granted. From then on `--machine laptop` finds the worker by what its node
advertises — its addresses, the port its listener is on, its identity — and tab-completion of
`--machine` offers each machine which is listening for runs, described by what it advertises:
`macos aarch64, 10 cores, load 0.31; fume 0.9.1`. Runs go to the machine which invited: a
machine which joined this one granted it no token, so to run in both directions, invite in both.

A machine beyond the swarm's reach can still be declared by hand, in
`~/.config/pyrocosm/machines.tel` or in fume's own configuration files, and `--machine` completes
to it too:

```
tel 1.0

machine linux-box
  host      build.example.org
  port      8091
  identity  sha256:3f9a…                     # from `fume hub identity` on that machine
  token     ~/.config/pyrocosm/tokens/linux-box   # a file holding the worker's token
  capability linux x86-64 quiet
```

The worker listens on TCP with TLS. Its identity is a self-signed certificate generated on the
first `fume listen` (or the first daemon start with `listen` in a config), shared by every
Pyrocosm tool on that machine and kept under `$XDG_STATE_HOME/pyrocosm/remote/`. A controller
pins that fingerprint and presents the token — the SSH known-hosts model, expressed in TLS. On
the worker, `listen` in a config file starts the listener with the daemon, `listen-port` sets
its port (8091 by default), and `listen-token` names the token it expects (a file, or the token
itself); without one, the machine's own token at `~/.config/pyrocosm/token` is generated and
used. `capability` words are reported to controllers. Each of the three is an option too:
`fume listen --listen-port 9000 --listen-token ~/secret --capability linux:quiet`. A port which
is not a whole number from 0 to 65535 is refused, and the listener is not started on another.
A worker runs one selection at a time and refuses a second controller as busy; Ctrl+C at the controller aborts the run on the worker, as
does a lost connection.

The two fumes need not be the same version: the worker never decodes a suite's events, so only
the layout of fume's own relay messages must agree, which the handshake checks by fingerprint
before anything is sent. The suite's Probably must match the controller's fume, as for a local
run.

## Status

The daemon, completions, manpage, configuration file, and the `run` and `list` subcommands are
working: suites are discovered from the classpath's `META-INF/services/probably.Suite` index
(and offered as tab-completions for `--suite`), and each selected suite is invoked IN-PROCESS
by default: it is loaded in a fresh child-first classloader (platform parent, so the suite's
own Soundness version never meets fume's) and Probably's `Streamer.stream` is called
reflectively — its erased `stream(String, String, OutputStream): int` crosses the classloader
boundary with JDK types alone. `--fork` runs each suite in a JVM of its own instead, through
Probably's `probably.Standalone` entry point, and its events reach the same board and report;
a suite built against a Probably too old for the event stream falls back to a forked JVM
automatically. `watch` is
not yet implemented and exits with status 15. Reporting is currently whatever each suite prints
(a pass/fail count per suite) plus a one-line suite-count summary; richer aggregated output is
planned.

A suite run in-process runs in the daemon's JVM, and so in the daemon's process state rather
than the invocation's: the daemon starts in `/`, with a sanitized environment, whichever
invocation happened to start it. A suite which resolves a relative path through the JVM's working
directory (`user.dir`, `javaBaseWorkingDirectory`, a relative `java.io.File`), or reads a
variable from the JVM's environment (`System.getenv`, `javaBaseEnvironment`), sees `/` and that
sanitized environment. Such a suite should be given what it needs explicitly — an absolute path
recorded at build time, say — or be run with `--fork`, which starts each suite's JVM in the
directory and with the environment `fume run` was invoked with.

A suite run with `--fork` is also given a temporary directory of its own, beneath the daemon's:
its JVM's `java.io.tmpdir`, and `TMPDIR` for whatever that JVM starts. The directory, and
whatever the suite left in it, is deleted once the JVM has exited, however it ended, so a
suite's forgotten scratch files do not outlive its run. In-process, a suite shares the daemon's
temporary directory, where they would stay.

Whatever a suite prints through the JVM's own streams while it runs in-process — a stray
`println`, a stack trace, a library's diagnostic — is captured rather than shown, since the
terminal is the board's while a run is up. It is appended to `$XDG_STATE_HOME/fume/output.log`
(`~/.local/state/fume/output.log`), announced in a line after the run, and shown as captured
output in the dashboard's report.

## Modules

Fume is structured as five build modules:

 - `relay`: the messages a controller and a worker exchange, and their codec; published as
   `dev.propensive:fume-relay`
 - `api`: the run record every run is persisted as, the JSON types the MCP server answers with
   and their schema, and the MCP server itself; published as `dev.propensive:fume-api`
 - `client`: all of fume's logic — the subcommands, flags, dispatch and the test-running
   machinery; published to Maven Central as `dev.propensive:fume-client`
 - `launcher`: the invocation point alone — `@main def fume() = externalize(runClient())` —
   depending on `fume-client` as a published Maven Central coordinate, so that Burdock can
   externalize it (unpublished; only buildable after a release)
 - `test`: fume's own Probably test suite (unpublished)

Fume's failures are named by [bolt codes](https://github.com/propensive/bolt), under the letter
`f` it shares with Pyrocosm and its other tools: its modules are subdivisions 29 (`api`), 30
(`relay`), 31 (`client`) and 32 (`launcher`), declared in `FumeBolts`, and what every code means
is recorded in Pyrocosm's `bolt.tel`. An MCP tool which cannot answer fails with `Api.Error`,
`↯/f.29.1.<reason>`, and a failure `fume` prints is announced after its code's label, as
`↯/f.31.3 no test suites were found on the classpath`. A connection to a worker which could
not be made carries Pyrocosm's code for the reason after its own, `↯/f.31.8/f.8.1.3`.
A worker's rejection of a run is reported in the same way, by the controller's code carrying
the worker's, as `↯/f.31.7.2/f.31.1.3 laptop rejected the run: the worker has no blob store`.

## Building

Before a first release (or to iterate locally), build and run fume without Maven Central:
```sh
make run    # publishLocal fume-client, assemble the launcher, run the fat jar
make test   # run fume's own test suite
make dev    # recompile fume.client on every source change
```

To build the self-fetching native launcher locally:
```sh
make fume                    # assemble, repackage with Burdock, emit the `fume` executable
make install                 # copy it to ~/.local/bin
```

A release is cut by tagging, not by make. Wait for CI to go green on the commit, and then `git tag -s X.Y.Z && git push --tags`: the tag fires
`.github/workflows/release.yml`, which publishes the `fume-client` jar and the repackaged
executables through the shared `release.sh` in
[propensive/.github](https://github.com/propensive/.github).

## Native launcher (Burdock)

The `launcher` module's entry point is wrapped in `externalize(…)`, which records the SHA-256 of
every jar on its compile classpath into `META-INF/burdock.deps`. `make fume` runs
`soundness.repackage` over the assembly, rewriting dependencies whose exact bytes are resolvable
on Maven Central (via deps.dev) into on-demand `Burdock-Require` downloads, and inlining the rest
from `~/.cache/burdock`. The result is then emitted as an Ethereal launch script — a single
self-extracting executable that starts (or attaches to) the fume daemon.

A useful side-effect of the Burdock bootstrap: fume's own classes (and its Soundness classes) are
loaded in a classloader whose parent is the _platform_ classloader, fully isolated from the
user-supplied `--classpath`, whose jars may contain different versions of the same Soundness
classes.

## License

Fume is copyright &copy; 2026 Jon Pretty & Propensive O&Uuml;, and is made available under the
[Apache 2.0 License](/LICENSE).
