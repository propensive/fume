                                                                                                  /*
┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓
┃                                                                                                  ┃
┃                          ╭────────╮                                                              ┃
┃                          │   ╭────╯                                                              ┃
┃                          │   │                                                                   ┃
┃                          │   ╰──╮╭───╮ ╭───╮╭───╮╌────╮╌────╮╭────────╮                          ┃
┃                          │   ╭──╯│   │ │   ││   ╭─╮   ╭─╮   ││   ╭─╮  │                          ┃
┃                          │   │   │   │ │   ││   │ │   │ │   ││   ╰─╯  │                          ┃
┃                          │   │   │   │ │   ││   │ │   │ │   ││   ╭────╯                          ┃
┃                          │   │   │   ╰─╯   ││   │ │   │ │   ││   ╰────╮                          ┃
┃                          ╰───╯   ╰────╌╰───╯╰───╯ ╰───╯ ╰───╯╰────────╯                          ┃
┃                                                                                                  ┃
┃    Fume, version 0.4.0.                                                                          ┃
┃    © Copyright 2026 Jon Pretty, Propensive OÜ.                                                   ┃
┃                                                                                                  ┃
┃    The primary distribution site is:                                                             ┃
┃                                                                                                  ┃
┃        https://propensive.dev/fume/                                                              ┃
┃                                                                                                  ┃
┃    Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file     ┃
┃    except in compliance with the License. You may obtain a copy of the License at                ┃
┃                                                                                                  ┃
┃        https://www.apache.org/licenses/LICENSE-2.0                                               ┃
┃                                                                                                  ┃
┃    Unless required by applicable law or agreed to in writing,  software distributed under the    ┃
┃    License is distributed on an "AS IS" BASIS,  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,    ┃
┃    either express or implied. See the License for the specific language governing permissions    ┃
┃    and limitations under the License.                                                            ┃
┃                                                                                                  ┃
┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛
                                                                                                  */
package fume

// `Relay` is fume's own message enum, not turbulence's `Relay`.
import soundness.{Relay as _, *}

import alphabets.hexLowerCase
import interpreters.posixInterpreter
import logging.silentLogging
import probably.TestEvent
// Explicit, so that it outranks the `Tool` the `soundness.*` wildcard exports (anthology's);
// `standard` is a package-level extension on it.
import pyrocosm.Tool
import pyrocosm.decodables.boolean
// How blocks are drawn in a terminal, as every Pyrocosm tool draws them: the table style, the
// text metric and the gauge palette.
import pyrocosm.standardRendering.given
import pyrocosm.{Advert, Attend, Blobs, Boards, Channel, Classpaths, Machine, Manner, Peer}
import pyrocosm.{Swarming, TerminalRenderer}
// The command line as every Pyrocosm tool reads it: the body of a command with its output, the
// words which are operands, the options a command does not take, and a repeatable flag.
import pyrocosm.{ambient, operands, strays, Repeated}
import systems.javaBaseSystem
import threads.platformThreads

// Fume as a Pyrocosm tool: `about`, `install`, `quit` and `--version` come from `Tool`, as
// does its configuration — every `Setting` below is read from its command-line flag first,
// then a `fume.`-prefixed system property, a `FUME_`-prefixed environment variable, the
// project's `.pyrocosm/fume/config.tel` and the user's `~/.config/fume/config.tel` — and the
// dashboard the daemon serves when a config says `serve`.
val Fume: Tool =
  // The MCP server, which lives outside this module, learns what the daemon knows here.
  McpServer.register(Answering)

  Tool
    ( t"fume",
      prose = t"Fume is the test runner for the Soundness ecosystem: it runs Probably tests " +
        t"and Sedentary benchmarks from a prebuilt classpath, discovering suites " +
        t"through the META-INF/services/probably.Suite index.",
      web   = fume.Dashboard.web,
      services = List(fume.Worker.service, fume.McpServer.service) )

// The exit statuses which are Fume's own, declared as objects (a `Status` must be an `object`,
// not a `val` — soundness#1811) so that the precise union of an `execute` block's result type
// documents them: `Status.Admissible` reifies the union, and the manpage's EXIT STATUS section
// is generated from it. They are numbered from 32, in the order declared, which is the range a
// tool has for its own (`Harness.statuses` checks it). What every tool can say has Pyrocosm's
// status, whichever tool says it: tests which failed end with `Tool.Failed` (1), a command line
// not understood with `Tool.UsageError` (2), and no classpath to find suites on with
// `Tool.Missing` (3).
object NoSuites extends Status(32, t"no test suites were found on the classpath")
object RunTimedOut extends Status(33, t"the run did not finish within its --timeout")
object NoCoverage extends Status(34, t"the code named by --coverage could not be covered")

// Fume's user interface, in one namespace: its subcommands, flags and settings. The object
// exists so each can carry its NATURAL name — `ui.Test`, `ui.Suite`, `ui.Classpath`,
// `ui.List` — without a package-level `val` shadowing the Soundness export of
// the same name for the whole `fume` package (which previously forced `TestF`-style suffixes
// and a fully-qualified `hellenism.Classpath`). Within this object's own body the members DO
// shadow those exports, so the declarations avoid the shadowed names: aliases are written
// `proscenium.List('c')` rather than `List('c')`.
object ui:
  val Run = Subcommand("run", "run the tests and benchmarks admitted by the selection")
  val List = Subcommand("list", "list the tests and benchmarks on the classpath")
  val Watch = Subcommand("watch", "watch the classpath jars and rerun tests on change")
  val Listen = Subcommand("listen", "run selections sent by fume on other machines until Ctrl+C")
  val Mcp = Subcommand("mcp", "say where the MCP server agents query about runs is served")

  // The classpath holding compiled test suites. Suites on it are discovered ONLY through the
  // `META-INF/services/probably.Suite` index which the beneficence compiler plugin writes;
  // fume never scans for classes. Entries are loaded in a child-FIRST `URLClassLoader` whose
  // parent is the PLATFORM classloader, so the user's jars may contain a different version of
  // the very Soundness classes fume itself is built from without either side seeing the
  // other's: fume's own classes live in the Burdock/Ethereal launcher's sibling loader (or the
  // system loader in a pre-release build), which the platform parent cannot reach. For the
  // same reason, fume must always discover its OWN classpath through the thread-context
  // classloader, never `java.class.path` or the system classloader, which under Burdock see
  // only the slim pre-repackage jar.
  //
  // A `Setting`, not a `Flag`, so a project can fix its classpath once in
  // `.pyrocosm/fume/config.tel` (one `classpath` entry per line — see `pyrocosm.Tool`) instead of
  // repeating it on every invocation; `-c`/`--classpath` and the `fume.classpath`
  // property/`FUME_CLASSPATH` variable replace it, all as ':'-separated entries. Its text is
  // read as a list of paths by where it was written (`classpathSetting`).
  val Classpath =
    Setting[Text]
      ( t"classpath",
        t"a jar or ':'-separated classpath holding compiled test suites",
        aliases = proscenium.List('c') )

  val Suite =
    Flag[Text]
      ( "suite",
        true,
        proscenium.List('s'),
        "run only the named suite, a class from META-INF/services/probably.Suite; every " +
          "discovered suite runs when unspecified" )

  // The kind restriction, one switch per kind. Each present flag adds its kind as a `kind:`
  // selection term for `probably.Selection.parse`, so combinations union (`--test --bench`
  // runs both), exactly as Probably's own `kind:` terms do; none present runs every kind.
  val Test =
    Flag[Unit]("test", false, Nil, "run ordinary unit tests; all kinds run when none is given")

  val Bench = Flag[Unit]("bench", false, Nil, "run benchmarks; all kinds run when none is given")

  val Stress =
    Flag[Unit]("stress", false, Nil, "run stress tests; all kinds run when none is given")

  val Profile = Flag[Unit]("profile", false, Nil, "run profiles; all kinds run when none is given")

  // The flag spellings of the selection grammar. Each lowers (`Selection.lower`) to the
  // positional wire term the suite parses — `--kind bench,stress` to `kind:bench kind:stress`,
  // `--tag slow` to `tag:slow`, `--axis N=4,8` to `N=4,8`, `--exclude tag:slow` to
  // `not:tag:slow` — so suites see one grammar however a selection is spelt, while each flag
  // gives tab-completion a clear anchor: its operand completes to the kinds, the tags on the
  // classpath, or the axes and values of the tests the other arguments identify.
  val Kind =
    Setting[Text]
      ( t"kind",
        t"run only these kinds, comma-separated: test, bench, stress, profile",
        aliases = proscenium.List('k') )

  val Tag =
    Flag[Repeated]
      ( "tag",
        true,
        proscenium.List('t'),
        "run only tests carrying any of these comma-separated tags; a repeated --tag must " +
          "also match" )

  val Axis =
    Flag[Repeated]
      ( "axis",
        true,
        proscenium.List('a'),
        "run only the cells satisfying an axis constraint such as N=4,8, N=4..64 or N=4..; " +
          "repeatable" )

  val Exclude =
    Flag[Repeated]
      ( "exclude",
        true,
        proscenium.List('x'),
        "exclude whatever this selection term would admit: a test, kind:bench, tag:slow or " +
          "N=4; repeatable" )

  val Axes = Flag[Unit]("axes", false, Nil, "with list: show each test's tags and axes")

  val Tags =
    Flag[Unit]
      ( "tags", false, Nil, "with list: show the distinct tags and how many tests carry each" )

  val Scan =
    Flag[Unit]
      ( "scan",
        false,
        Nil,
        "with list: run each suite's body to list its tests, rather than read the index of " +
          "them" )

  // The code whose coverage a run records: a class (`fume.Selection`), a package (`fume`),
  // a glob over class names (`fume.S*`), a source file (`src/client/fume.Selection.scala`), a
  // directory of them (`src/client`) or a glob over their paths (`src/**/*.scala`), recompiled
  // with probes from the TASTy the classpath holds for it (see `Coverage`).
  val Coverage =
    Flag[Repeated]
      ( "coverage",
        true,
        Nil,
        "record which tests reach the code of a class, such as mypackage.MyClass, a package, " +
          "a source file or directory, such as src/core, or a glob over either, such as " +
          "'mypackage.My*' or 'src/**/*.scala'; repeatable" )

  // A program of suites, where there is no classpath: see `Program`. `--platform` is the
  // word the run is recorded with, for a program whose name does not say where it runs.
  val Program =
    Setting[Text]
      ( t"program",
        t"a program of suites to run in place of a classpath: an executable, a .js script for " +
          t"node, a .wasm component for wasmtime, or the command which runs one" )

  val Platform =
    Setting[Text]
      ( t"platform",
        t"with --program, where the program runs: native, js, wasi, android or any other word" )

  val Fork =
    Flag[Unit]
      ( "fork",
        false,
        Nil,
        "run each suite in a JVM of its own, in this directory and environment, with a temporary " +
          "directory of its own" )

  // Single-valued options are `Setting`s rather than `Flag`s, so each is also configurable
  // through the `Configurator` cascade `Fume.standard` provides; the camelCase name derives the
  // `--fail-fast` flag, the `fume.fail.fast` system property and the `FUME_FAIL_FAST`
  // environment variable. Like a flag, a setting must be read outside `execute` to register
  // for tab-completion.
  val FailFast = Setting[Boolean](t"failFast", t"stop after the first failing test")

  // The port `fume serve` listens on; `--port`, the `fume.port` property, `FUME_PORT` and
  // `port` in either config file all reach it — and `Tool` reads the same keyword for the
  // dashboard it serves from the daemon when a config says `serve`.

  // Remote execution: `--machine <name>` sends the selection to another machine whose fume
  // daemon is listening — one on the swarm, found by what its node advertises, or one declared
  // in a `machine` block of the configuration (fume's, or the shared
  // `~/.config/pyrocosm/machines.tel`). `listen-port` is the port `fume listen` accepts
  // controllers on, and the port the daemon listens on when a config says `listen`.
  val Machine = Setting[Text](t"machine", t"run the selection on this machine of the swarm")

  val ListenPort: Tool.PortSetting =
    Tool.port
      ( t"listenPort",
        pyrocosm.Ports.fumeListener,
        t"the port on which `fume listen` accepts other machines' runs" )

  // What else the listener reads (`Worker.service` declares it, with its port): the token a
  // controller must present, as a file which holds it or as the token itself, in place of this
  // machine's own. The words which describe this machine to a controller are every tool's
  // `capability` (`Tool.ui.Capability`), which the listener declares too.
  val ListenToken =
    Setting[Text]
      ( t"listenToken",
        t"the token `fume listen` expects of a controller: a file holding it, or the token" )

  // The MCP server: `mcp-port` is the port the daemon serves it on, from its start, where it
  // is to have one of its own. `retention` is how many runs the runs directory keeps.
  val McpPort: Tool.PortSetting = fume.McpServer.listening

  val Retention =
    Setting[Text](t"retention", t"how many runs to keep in the runs directory; 200 by default")

  // The load gate: hold the run back until the system's 1-minute load average has fallen
  // below this value. A `Setting`, so a benchmarking workspace can fix a house threshold in
  // `.pyrocosm/fume/config.tel` (`maxLoad 0.5`) and still override it per invocation;
  // `--max-load`, the `fume.max.load` property and `FUME_MAX_LOAD` all reach it.
  //
  // `Setting[Text]`, decoded where it is read: distillate's `Double is Decodable in Text`
  // demands an ambient `Tactic`, and declaring a fume-local given for a type as common as
  // `Double` would compete with it at every other decode site in the package.
  val MaxLoad =
    Setting[Text]
      ( t"maxLoad",
        t"wait until the system load average falls below this value before running" )

  // The run-length multiplier, forwarded to each suite as probably's `--scale=<factor>`: every
  // declared benchmark, stress-test and profile target duration is multiplied by it, so 2
  // runs each measurement twice as long and 0.25 a quarter as long. Geometric, so the
  // durations keep their proportions to one another; the suite's own source is untouched.
  //
  // It reaches the suite through the selection arguments, which is fume's only channel to a
  // suite. A suite built against a Soundness that predates `--scale` reads it as an axis
  // constraint on an axis named `--scale`, which no test has, and a constraint on an absent
  // axis admits everything — so an old suite silently ignores the flag and runs normally,
  // rather than losing its selection. Sent only when asked for, all the same.
  val DurationScale =
    Setting[Text]
      ( t"durationScale",
        t"multiply every benchmark, stress and profile duration by this factor" )

  // The run-length budget, from which the multiplier above is DERIVED rather than stated: a
  // schedule pre-pass sums the expected measuring time of every admitted benchmark, stress
  // test and profile, and the factor that fits that sum into the budget is forwarded as
  // `--scale=`. Seconds when bare (`90`), or suffixed (`90s`, `10m`, `2h`). Only measurement
  // time is budgeted — staging, compilation and unit tests are on top — so the run completes
  // in APPROXIMATELY the asked-for time, not exactly. Mutually exclusive with
  // `--duration-scale`, which wins: a stated factor is deterministic where a derived one
  // depends on what the selection admits.
  val Target =
    Setting[Text]
      ( t"target",
        t"scale benchmark, stress and profile durations to fit this total running time" )

  // The whole run's deadline: wall-clock time from the run's start — the `--target` listing
  // pre-pass and the `--max-load` wait included — to its report, in the same forms as
  // `--target`. When it passes, the run stops as Ctrl+C stops it, with a partial report, but is
  // recorded as `timed-out` and exits with its own status. A streaming suite is cancelled where
  // it stands, and a forked suite's JVM is killed; a LEGACY in-process suite (`Suite#invoke`)
  // cannot be interrupted safely, so the deadline takes effect when it returns.
  val Timeout =
    Setting[Text]
      ( t"timeout",
        t"abort the run if it has not finished within this time, such as 90, 45s or 10m" )

  // The compiler options, space-separated, which the code named by `--coverage` was compiled
  // with and which its recompilation must therefore repeat, beyond those Soundness itself is
  // compiled with (which `probably.Instrumenter` already has): an option which changes the
  // code the compiler generates, such as `-Yexplicit-nulls`, not one which only checks it.
  val CoverageOptions =
    Setting[Text]
      ( t"coverageOptions",
        t"compiler options, space-separated, the code named by --coverage was compiled with" )

// The options which take a value, in whichever subcommand: what tells a selection term from
// the word after `--classpath` or `--tag` (`operands`), since nothing else on a command line
// says which it is. A setting is read with a value even where its meaning is yes or no, as
// `--fail-fast` is.
private val valued: List[Flag | Setting] =
  List
    ( ui.Classpath, ui.Suite, ui.Kind, ui.Tag, ui.Axis, ui.Exclude, ui.FailFast, ui.MaxLoad,
      ui.DurationScale, ui.Target, ui.Machine, ui.ListenPort.setting, ui.ListenToken,
      Tool.ui.Capability, ui.McpPort.setting, ui.Retention, ui.Timeout, ui.Coverage,
      ui.CoverageOptions, ui.Program, ui.Platform )

// The options each subcommand takes, for it to refuse any other (`strays`): an option nothing
// reads would otherwise be dropped without a word, and a mistyped `--fail-fats` run every test.
// The settings of the daemon's services are no one subcommand's, and are taken by them all.
private val switches: List[Flag | Setting] = List(ui.Test, ui.Bench, ui.Stress, ui.Profile)
private val forking: List[Flag | Setting] = List(ui.Fork)
private def runOptions: List[Flag | Setting] = valued + switches + forking + serviceOptions

private val listing: List[Flag | Setting] =
  List(ui.Classpath, ui.Suite, ui.Kind, ui.Tag, ui.Axis, ui.Exclude, ui.Axes, ui.Tags, ui.Scan)

private def listOptions: List[Flag | Setting] = listing + switches + forking + serviceOptions
private val watching: List[Flag | Setting] = List(ui.Classpath, ui.Suite, ui.FailFast)
private def watchOptions: List[Flag | Setting] = watching + switches + serviceOptions
// `listen` takes the listener's settings, which its service declares.
private def listenOptions: List[Flag | Setting] = serviceOptions
private def serviceOptions: List[Flag | Setting] = Fume.serviceSettings

// Reads all four kind switches — unconditionally, so that every one of them registers for
// tab-completion (see the note in `runClient`) — and yields the `kind:` terms they select.
private def selectedKinds(using Cli, Interpreter): List[Text] =
  val test: Boolean = ui.Test().present
  val bench: Boolean = ui.Bench().present
  val stress: Boolean = ui.Stress().present
  val profile: Boolean = ui.Profile().present

  val pairs: List[(Boolean, Text)] =
    List((test, t"test"), (bench, t"bench"), (stress, t"stress"), (profile, t"profile"))

  pairs.filter(_(0)).map(_(1))

// The client's command dispatch. The `@main` entry point and burdock's `externalize` wrapper
// live alone in the `launcher` module (`src/launcher/fume_launcher.scala`), which depends on
// this module as a PUBLISHED Maven artifact — so `externalize` records its Central jar hash and
// the repackager turns it into an on-demand `Burdock-Require` download instead of inlining it.
// An object rather than a top-level method, so that it can declare its use of the global
// `threads` the completions executive supervises under and the `Watcher` the daemon watches its
// state files with: a top-level definition can carry no `uses` clause.
object Client uses parasite.threads, surveillance.Watcher:
  def run(): Unit =
    // `Fume.standard` handles the standard subcommands (`about`, `install`, `quit`) and
    // `--version` first, and provides the full configuration cascade every `Setting` read below
    // resolves through: the command-line flag always wins (handled structurally by `Setting`),
    // then `fume.*` system properties, `FUME_*` environment variables, the project's
    // `.pyrocosm/fume/config.tel` — resolved from the INVOCATION's working directory (each
    // daemon client has its own), never the daemon process's — and the user's own.
    // What escapes a command is reported, on standard error and with `Tool.Crashed`, and never
    // silently.
    given Backstop = Fume.backstop

    // The completions executive supervises under the global `threads`, a capability it declares it
    // uses; `cli` takes a pure executive, so it is vouched pure here.
    given executive: exoskeleton.executives.CompletionsExecutive =
      scala.caps.unsafe.unsafeAssumePure(executives.completionsExecutive)

    // The block given to `standard` is checked as an argument, though `standard` is inline and
    // expands it in place: it holds the `Cli`, the `Resident` and the `Monitor` which `standard`
    // is given too, and separation checking refuses that. It is vouched pure, since `standard`
    // does no more with it than call it.
    cli:
      val work: Configurator -> Execution =
        scala.caps.unsafe.unsafeAssumePure: (configurator: Configurator) =>
          given Configurator = configurator
          dispatch()

      Fume.standard(work(summon[Configurator]))

// The dispatch is a method rather than the body of the `cli` block: that block runs on a
// connection's task and may retain only what is durable, a rule the inline body's closures (every
// `safely`, the tasks a run spawns) fail under, where a method's are typed on their own.
private def dispatch()
  ( using Cli, Resident, Monitor, Environment, Interpreter, Configurator )
:   Execution =

  // The run command's whole body, shared by `fume run …` and the BARE `fume …` (running is
  // the default when no subcommand is given).
  def runSelection(rest: List[Argument]) =
    // A program stands where a classpath would, and is a classpath of nothing to whatever
    // reads one: its index of tests is empty, and its loader has no Probably to ask anything of.
    val program: Optional[Program] = ui.Program().let(fume.Program(_, ui.Platform()))
    val configured: Optional[LocalClasspath] = classpathSetting()

    val classpath: Optional[LocalClasspath] =
      program.lay(configured): _ => LocalClasspath()

    val suite: Prospective[Text] = suiteFlag(classpath)
    val kinds: List[Text] = selectedKinds + kindSetting().lay(Nil: List[Text])(List(_))
    val terms: List[Text] = selectionTerms(rest)
    val words: List[Text] = Selection.words(rest.map { (argument: Argument) => argument() }, terms)
    val tags: Prospective[Repeated] = tagFlag(classpath)
    val axes: Prospective[Repeated] = axisFlag(classpath, words)
    val excludes: Prospective[Repeated] = excludeFlag(classpath)
    val failFast: Boolean = ui.FailFast().or(false)
    val maxLoad: Optional[Text] = ui.MaxLoad()
    val durationScale: Optional[Text] = ui.DurationScale()
    val target: Optional[Text] = ui.Target()
    val timeout: Optional[Text] = ui.Timeout()
    val covered: Prospective[Repeated] = coverageFlag(classpath)
    val coverageOptions: Optional[Text] = ui.CoverageOptions()
    val fork: Boolean = ui.Fork().present
    val unknown: List[Text] = rest.strays(runOptions)
    val executors: List[Executor] = Executor.all(machines())
    val where: Optional[Text] = machineSetting(executors)

    val retention: Int = ui.Retention() match
      case text: Text => safely(text.as[Int]).or(200)
      case _          => 200

    val workspace: Text = summon[Cli].workingDirectory.directory()

    completeTerms(classpath, rest)

    // The flags read above as `Prospective`s are resolved in the body, which `ambient` allows
    // as `execute` does.
    ambient:
      // A program is run where it is: another machine has neither it nor what runs it.
      val machine: Optional[Machine] =
        if program.present then Unset
        else where.let: name => executors.seek(_.machine.name == name).let(_.machine)

      classpath match
        case _ if !unknown.nil =>
          Fume.misuse(t"fume [run] [options] [terms...]", unknown)

        case _ if program.absent && where.present && machine.absent =>
          Narration.announce
            ( t"no machine named ${where.or(t"")} is on the swarm or declared",
              FumeBolts(FumeBolts.noMachine) )

          Narration.announce
            ( t"  `fume hub join <invitation> ${where.or(t"")}` admits this one to it" )

          Tool.NoMachine

        case classpath: LocalClasspath =>
          // A scoped path (`threads/0a48bc`) is fume's own form of term, resolved here to
          // the ids it leads to, which is what the suites — and everything below — read.
          val selectionArgs: List[Text] =
            Suites.index(classpath).resolve:
              Selection.lower
                ( kinds,
                  tags().lay(Nil: List[Text])(_.values),
                  axes().lay(Nil: List[Text])(_.values),
                  excludes().lay(Nil: List[Text])(_.values),
                  terms )

          // The suites to run: those the selection reaches, by the classpath's index of
          // tests, so that a selection naming one test runs the suite declaring it and not
          // the body of every other (see `Suites.reached`). A selection reaching no suite
          // is the run every suite would have reported nothing for: it passes, and says so.
          //
          // A program has no index: its suites are those it names, and each is run, since
          // nothing says which of them the selection could reach.
          val discovered: List[Text] = program.lay(Suites.discover(classpath))(_.suites())
          val chosen: Optional[Text] = suite()

          val suites: List[Text] =
            program.lay(selectSuites(classpath, chosen, selectionArgs)): _ =>
              chosen.lay(discovered): chosen => discovered.filter(_ == chosen)

          // The code whose coverage is asked for, recompiled with probes — unless it has been
          // before — once it is known that there is something to run. Coverage is read out of
          // the suites' own classloader, so only an in-process run on this machine has any.
          val coverageTerms: List[Text] = covered().lay(Nil: List[Text])(_.values)
          val runnable: Boolean = !discovered.nil && !suites.nil

          val planned: (Optional[fume.Coverage.Plan], List[Text]) =
            if coverageTerms.nil || !runnable then (Unset, Nil: List[Text])
            else if fork || where.present || program.present then
              ( Unset,
                List
                  ( t"--coverage applies to a run in this process: not with --fork, --machine " +
                      t"or --program" ) )
            else
              Narration.announce(t"preparing coverage of ${coverageTerms.join(t", ")}")

              fume.Coverage.plan
                ( classpath,
                  coverageTerms,
                  coverageOptions.lay(Nil: List[Text])(_.cut(t" ").filter(_ != t"")),
                  fume.Coverage.directory )

          val coverage: Optional[fume.Coverage.Plan] = planned(0)
          val uncovered: List[Text] = planned(1)

          if discovered.nil || chosen.lay(false) { chosen => !discovered.has(chosen) } then
            Narration.announce
              ( program.lay(t"no test suites were found on the classpath"): program =>
                  t"${program.name} named no test suites when asked for them with --suites",
                FumeBolts(FumeBolts.noSuites) )

            NoSuites
          else if suites.nil then
            Narration.announce(t"no suite on the classpath declares a test the selection admits")
            Exit.Ok: Exit
          else if !uncovered.nil then
            uncovered.each(Narration.announce(_))
            NoCoverage
          else
            // What the suites run from: the classpath as given, or, for coverage, with the
            // recompiled classes ahead of it. Everything else — the index of tests, the
            // forecast, the run's record — is of the classpath as given.
            val running: LocalClasspath = coverage.let(_.classpath).or(classpath)

            // A positive factor becomes probably's `--scale=<factor>`; anything else is
            // reported and dropped, like `--max-load` above, so that a mistyped multiplier
            // costs a warning rather than a run. The factor is checked here but forwarded
            // VERBATIM — the text the user wrote is what the suite parses, so no rounding
            // or reformatting can creep in on the way.
            val scaleTerm: Optional[Text] =
              durationScale.lay(Unset: Optional[Text]): text =>
                if safely(text.as[Double]).lay(false)(_ > 0.0) then t"--scale=$text" else Unset

            if durationScale.present && scaleTerm.absent
            then Narration.announce(t"--duration-scale must be a positive number; ignoring it")

            if durationScale.present && target.present
            then Narration.announce
              ( t"--target and --duration-scale are mutually exclusive; using --duration-scale" )

            // How the report is printed is Pyrocosm's to say (`Manner`): rich for a reader at a
            // terminal; terse where the output is piped or an agent reads it, each failed test
            // a line which names its place; and with a workflow's annotations besides, in
            // GitHub Actions. The same renderer draws the board and the report, so a result
            // looks the same on both.
            val manner: Manner = Manner.detect()
            val renderer: TerminalRenderer = TerminalRenderer()

            import probates.cancelProbate
            import dysasymptotics.linearSize

            if chosen.absent && suites.size < discovered.size
            then Narration.announce
              ( t"the selection reaches ${suites.size} of ${discovered.size} suites" )

            // ONE model and ONE board for the whole run: every suite's events fold into the
            // same model, so the progress gauge counts every scheduled test of the run and
            // the report renders once, at the end, grouped by suite.
            //
            // The live board is a rich report's, on a screen (`Boards.board`): a terse run (CI,
            // an agent) folds its events quietly, and so does a piped one, each printing its
            // report once at the end. The run's display is built whenever someone can see
            // it: on this terminal, or through the dashboard `fume serve` is serving.
            if fork && machine.present
            then Narration.announce(t"--fork does not apply to a remote run; ignoring it")

            program.let: program =>
              if where.present
              then Narration.announce(t"--machine does not apply to a program; running it here")

              Narration.announce:
                t"running ${suites.size} suites of ${program.name} on " +
                  RunRecord.platformName(program.platform)

            // `--fork` runs each suite in a JVM of its own, in the invocation's directory and
            // environment, where in-process a suite sees the daemon's, which belong to no
            // invocation; and with a temporary directory of its own (`Scratches`). A suite whose
            // Probably has `probably.Standalone` streams its events from there into the same
            // model and board as an in-process one; an older one is forked the legacy way, and
            // renders its own report, so there is no board.
            val loader: Classloader = running.classloader(Classloader.Delegation.Preferential)
            val legacyFork: Boolean = program.absent && fork && !EventStream.forkable(loader)

            val model = Model()

            // The run's name, as its record will have it: the invocation's directory.
            val title: Text = RunRecord.name(workspace, t"${suites.size} suites")

            // The run's id, which its journal entry, its directory and its job will all have:
            // reserved here, before the run is entered in the journal, since the board's gauge
            // is the job's and must have its id (`Boards.board`), or the run would be shown
            // twice wherever the daemon's jobs are shown beside a board's own progress.
            val runId: Text = Runs.id(now())

            val terminal: Optional[pyrocosm.Board] =
              if legacyFork then Unset else Boards.board(title, manner, runId)

            val shown: Boolean = terminal.present

            // The run's progress, forecast from the last run of this classpath where it can
            // be: the board's status line, ticking as the suites go by.
            //
            // Where the last run is no guide to how many tests there will be — a suite it
            // never ran, or any suite once the selection narrows the run — the count is
            // what the classpath's index of tests declares for the selection, which costs
            // a read of the index and runs nothing.
            // What the forecast is kept under: the classpath, or the program in its place.
            val source: Text = program.lay(classpath())(_.name)
            val forecast: Forecasts.Forecast = Forecasts.load(source, Forecasts.directory)
            val narrowed: Boolean = !selectionArgs.nil
            val index: Index = Suites.index(classpath)

            def declares(suite: Text): (Text, Int) =
              suite -> index.tests(suite).count(Index.admits(_, selectionArgs))

            val declared: Map[Text, Int] =
              suites.filter: suite => index.knows(suite) && (narrowed || !forecast.known(suite))
              . map(declares).to[Map]

            val progress: Progress = Progress(suites, forecast, declared)

            val display: Optional[Display] =
              if (shown || Server.serving) && !legacyFork
              then Display(model, title, progress, terminal.or(pyrocosm.Board(title, job = runId)))
              else Unset

            // The board this terminal shows, which is the display's where there is a screen
            // for it.
            val screen: Optional[pyrocosm.Board] = if shown then display.let(_.board) else Unset

            // Ctrl+C at the client arrives here as a trapped SIGINT: the current suite's
            // event consumption stops, the partial report renders, and no further suite
            // starts. (The suite's threads — and any measurement JVMs a staged benchmark
            // has spawned — are cancelled, not awaited.) The run then ends as every
            // interrupted command does, with `Tool.Aborted`, whatever its tests had made of
            // themselves by then.
            //
            // The watch is made once there is a board for it to be given, since a board which
            // is up has the interrupt as its own: leaving it (Escape, Ctrl+C or Ctrl+D, or the
            // signal) is told to the watch as the signal is where there is no board.
            val watch: Attend.Watch = Attend.watch(board = display.let(_.board))

            // The `--timeout` watchdog, started here so that the deadline bounds everything
            // the run does: when it passes, it aborts the run just as Ctrl+C would, and
            // `timedOut` records why. It polls rather than sleeping out the whole deadline,
            // so that it ends with the run (`settled`) instead of lingering in the daemon.
            val deadline: Optional[Long] = timeout.let(Budget.parse(_))

            if timeout.present && deadline.absent
            then Narration.announce
              ( t"--timeout must be a positive duration such as 90, 45s or 10m; ignoring it" )

            val timedOut: Atomic[Boolean] = Atomic(false)
            val settled: Atomic[Boolean] = Atomic(false)

            deadline.let: nanos =>
              val expiry: Instant over Unix = now() + (nanos.toDouble/1e9)*Second

              async:
                while !settled() && now() < expiry do snooze(0.1*Second)

                if !settled() then
                  timedOut() = true
                  watch.interrupt()

              ()

            // What an aborted run's partial report is headed with.
            def stopped(): Text =
              if timedOut()
              then t"timed out after ${Budget.show(deadline.or(0L))}; the partial report follows"
              else t"aborted; the partial report follows"

            // The listing pre-pass over every suite: each runs with `--list` on the event
            // protocol, emitting one `TestScheduled` per admitted test — with its real ref,
            // so paths group correctly whatever characters the names contain. Listing still
            // RUNS every suite body (only the assertions are skipped), so it is done only
            // when a `--target` budget has to be priced from the schedule — never merely to
            // seed the board, whose rows appear as the suites stream. The schedule also seeds
            // the model, and decides — once, for the whole classpath — whether the suites
            // can stream at all: `false` sends the run down the legacy path without a board.
            //
            // The suites stream through ONE classloader, here and in the run below, when
            // their Probably allows it (`EventStream.reentrant`): a suite memoizing its
            // runner on first use — and a suite that INVOKES another top-level suite as a
            // nested one (as proscenium's does) memoizing that suite's runner too, so a later
            // invocation in the same loader would report nothing — is what a fresh loader per
            // suite guarded against, and older suites still get one.
            val wantsBudget: Boolean = target.present && scaleTerm.absent

            val shared: Optional[Classloader] =
              if EventStream.reentrant(loader) then loader else Unset

            // One suite's run on the event protocol: in-process, or with `--fork` in a JVM of
            // its own.
            def streamed(suite: Text, args: List[Text])
              ( sink:     EventStream.Sink^,
                abort:    () => Boolean,
                captured: (Text, Text) => Unit )
            :   Optional[EventStream.Outcome] =

              program match
                case program: Program => program.frames(suite, args)(sink, abort, captured)

                case _ =>
                  if fork then EventStream.forked(running, suite, args)(sink, abort, captured)
                  else EventStream.frames(running, suite, args, shared)(sink, abort, captured)

            val schedule: scala.collection.mutable.ListBuffer[TestEvent.TestScheduled] =
              scala.collection.mutable.ListBuffer()

            val listed: Optional[Boolean] =
              if legacyFork || !wantsBudget then Unset else
                Narration.announce(t"pricing the budget: listing ${suites.size} suites")

                def collect(event: TestEvent): Unit =
                  model.handle(event)

                  event match
                    case scheduled: TestEvent.TestScheduled =>
                      schedule.append(scheduled)
                      model.listed()

                    case _ =>
                      ()

                // The abort thunk is passed explicitly: the DEFAULT argument's root
                // capability cannot flow into `safely`'s enclosing function under capture
                // checking.
                def recur(remaining: List[Text]): Boolean = remaining match
                  case _ if watch.interrupted =>
                    true

                  case head :: tail =>
                    Narration.announce(t"  listing $head")
                    model.enter(head)

                    val outcome: Optional[EventStream.Outcome] =
                      safely:
                        streamed(head, t"--list" :: selectionArgs)
                          ( EventStream.Sink.decoding(collect(_)),
                            () => watch.interrupted,
                            (_, _) => () )

                    outcome match
                      case EventStream.Outcome.Completed(_) => recur(tail)
                      case _                                => false

                  case _ =>
                    true

                recur(suites)

            // With a budget (and no explicit factor), the schedule prices the selection and
            // the factor is derived. A budget that buys nothing — no timed tests admitted,
            // or no suite able to stream its schedule — changes nothing.
            val budgetTerm: Optional[Text] =
              if !wantsBudget then Unset else
                target.let(Budget.parse(_)).lay(Unset: Optional[Text]): nanos =>
                  val priced: Long = Budget.expected(schedule.toList.to(List))

                  if priced == 0L then
                    Narration.announce:
                      t"the selection has no timed measurements; ignoring --target"

                    Unset
                  else
                    val factor: Text = Budget.factor(nanos, priced)

                    Narration.announce:
                      t"the selection expects ${Budget.show(priced)} of measurement; " +
                        t"scaling by $factor to fit ${Budget.show(nanos)}"

                    t"--scale=$factor"

            if target.present && scaleTerm.absent && budgetTerm.absent &&
              target.let(Budget.parse(_)).absent
            then Narration.announce
              ( t"--target must be a positive duration such as 90, 45s or 10m; ignoring it" )

            val scaleTerms: List[Text] =
              scaleTerm.or(budgetTerm).lay(Nil: List[Text])(List(_))

            // One worker behind the traversal, when the suites' Probably queues (see
            // `EventStream.queued`): each suite's code between tests runs once, its rows
            // appear as it is traversed, and declaration order is kept.
            val workerTerms: List[Text] =
              if !legacyFork && EventStream.queued(loader) then List(t"--workers=1") else Nil

            // Failed assertions are diagnosed, when the suites' Probably can (see
            // `EventStream.diagnostic`): nothing is computed for an assertion which passes.
            //
            // A program is asked for what needs no compiler where it runs: the two sides of
            // a failed equality contrasted, and each value as a programmer would write it.
            val diagnosisTerms: List[Text] =
              if program.present then List(EventStream.portableDiagnosis)
              else if !legacyFork && EventStream.diagnostic(loader) then List(EventStream.diagnosis)
              else Nil

            val args: List[Text] = scaleTerms + workerTerms + diagnosisTerms + selectionArgs

            // The load gate, if `--max-load` asked for one. It is entered with the run
            // (`gated`, below), before its board, and AFTER the signal trap above, so Ctrl+C
            // during the wait interrupts the watch and the run then finishes immediately
            // without starting a suite. A value that does not parse (or is not positive) is
            // reported and ignored rather than failing the run: the gate is an optimisation
            // for measurement quality, never a precondition.
            val threshold: Optional[Double] =
              maxLoad.lay(Unset: Optional[Double]): text =>
                safely(text.as[Double]).lay(Unset: Optional[Double]): value =>
                  if value > 0.0 then value else Unset

            if maxLoad.present && threshold.absent
            then Narration.announce(t"--max-load must be a positive number; not waiting")

            // The run is entered in the daemon's journal for its whole duration, its wait for
            // the load included: it moves to the completed list at the end, whichever way it
            // ends — and persisted in the runs directory from this moment, with each suite's
            // frames beside it. It is a job of the daemon's from the same moment to the same
            // end, called off as an interrupt at this terminal would call it off.
            val journalId: Text =
              Journal.start
                ( workspace,
                  summon[Resident].pid.value.show,
                  Invokers.detect,
                  program.lay(classpath().cut(t":"))(_.command),
                  args,
                  suites,
                  machine.let(_.name).or(Machine.Identity.local.hostname),
                  program.let(_.platform),
                  runId )
                ( () => watch.interrupt() )

            Journal.prune(retention)
            Server.open(journalId, model)
            display.let: display => Server.attach(journalId, display)

            // Each suite's number in the run, which names its files in the run directory.
            val numbers: Map[Text, Int] =
              suites.indexed.map { (suite, ordinal) => suite -> (ordinal.n0 + 1) }.to[Map]

            def number(suite: Text): Int = numbers(suite).or(0)

            // The display's own repaint task: ten times a second at most, whenever events have
            // marked it, until the run is over. The event consumer only marks.
            display.let: display =>
              async:
                var tick: Int = 0

                while !model.finished do
                  display.repaint(force = tick%10 == 0)
                  tick += 1
                  snooze(0.1*Second)

              ()

            // The run's job is told how far the run has got, twice a second, for as long as the
            // run is in the journal: which is what a machine with no board and no dashboard
            // open says of the run, on the swarm.
            async:
              while Journal.running(journalId) do
                Journal.progress(journalId, Blocks.progress(model.state(), progress))
                snooze(0.5*Second)

            // The run's work, behind the board where this terminal shows one
            // (`Boards.showing`): the board opens a moment into the work, so a run that
            // finishes at once never flashes the alternate screen, stays up until the LAST
            // suite has streamed, and is closed, and the terminal restored, before anything
            // of the report is printed. The wait for the load comes BEFORE the board, and is
            // said on standard error: while a board is up, an interrupt is the terminal's to
            // take, and a wait which may be a long one must end at Ctrl+C.
            def gated[result](work: => result): result =
              try
                threshold.let(Load.settle(_, display, watch))
                Boards.showing(screen)(work)
              finally model.finish()

            // A handler failure (the model or the board threw) per suite, reported once the
            // board has left the alternate screen so the trace is not lost with it.
            val consumerFailures: scala.collection.mutable.ListBuffer[(Text, Throwable)] =
              scala.collection.mutable.ListBuffer()

            // What each suite printed through the JVM's streams, kept off the terminal
            // while the board may be up, and logged once the run is over.
            val captures: scala.collection.mutable.ListBuffer[Captures.Captured] =
              scala.collection.mutable.ListBuffer()

            // What a suite printed outside its report, stored in the run directory as the
            // suite ends; whether it printed anything is recorded with the suite.
            def captureOf(suite: Text): Boolean =
              captures.find(_.suite == suite) match
                case scala.Some(captured) => Runs.capture(journalId, number(suite), captured)
                case _                    => false

            // The name of a suite's frame file, once its writer was opened.
            def eventsOf(suite: Text, writer: Optional[Runs.Writer]): Optional[Text] = writer match
              case _: Runs.Writer => Runs.eventsFile(number(suite))
              case _              => Unset

            // The LEGACY loop: each suite runs through `Suite#invoke` in-process (or, with
            // `--fork`, in its own JVM) and renders its own report, so only the verdict —
            // its exit status — reaches fume. Also the tail of an event run whose classpath
            // turned out unable to stream.
            def legacyRun(remaining: List[Text], failures: Int, ran: Int): (Int, Int) =
              remaining match
                case _ if watch.interrupted =>
                  (failures, ran)

                // A program's suites have no other way to be run than the one which failed.
                case _ :: _ if program.present =>
                  (failures + remaining.size, ran + remaining.size)

                case head :: tail =>
                  Narration.announce(t"running $head")
                  Journal.began(journalId, head)
                  progress.begin(head)
                  val suiteStarted: Instant over Unix = now()

                  val passed: Boolean =
                    invokeSuite(running, head, args, fork, () => watch.interrupted, journalId)

                  Journal.record(journalId, head, passed, Unset, suiteStarted, Unset, false)
                  progress.end(head)
                  Narration.announce(if passed then t"$head: passed" else t"$head: FAILED")
                  val failures2 = if passed then failures else failures + 1

                  if !passed && failFast then (failures2, ran + 1)
                  else legacyRun(tail, failures2, ran + 1)

                case _ =>
                  (failures, ran)

            // The EVENT loop: each suite streams, from its own classloader, into the one
            // model. A suite's own totals — for the journal, and for the empty-selection
            // rule — are the difference between the document before and after it ran.
            // Yields the suites left unrun when the classpath proves unable to stream (only
            // ever on the first suite, when no listing pass decided it earlier), for the
            // legacy loop.
            def eventRun(remaining: List[Text], failures: Int, ran: Int)
            :   (Int, Int, List[Text]) =

              remaining match
                case _ if watch.interrupted =>
                  (failures, ran, Nil: List[Text])

                case head :: tail =>
                  // The board owns the screen while it is up; a line printed beneath it
                  // would be lost when the screen is restored.
                  if !shown then Narration.announce(t"running $head")
                  Journal.began(journalId, head)
                  progress.begin(head)
                  val suiteStarted: Instant over Unix = now()
                  val before: Model.State = model.state()
                  val beforeTotals: Doc.Totals = Documenting.totals(before)
                  model.enter(head)

                  // The frames are teed into the run directory as they arrive.
                  val writer: Optional[Runs.Writer] = Runs.writer(journalId, number(head))

                  val sink: EventStream.Sink =
                    Runs.tee
                      ( writer,
                        EventStream.Sink.decoding: event =>
                          model.handle(event)
                          display.let(_.refresh()) )

                  val outcome: Optional[EventStream.Outcome] =
                    try
                      streamed(head, args)
                        ( sink,
                          () => watch.interrupted,
                          (out, err) => captures.append(Captures.Captured(head, out, err)) )
                    finally writer.let(_.close())

                  def next(passed: Boolean, totals: Optional[Doc.Totals]): (Int, Int, List[Text]) =
                    Journal.record
                      ( journalId, head, passed, totals, suiteStarted, eventsOf(head, writer),
                        captureOf(head) )

                    progress.end(head)
                    val failures2 = if passed then failures else failures + 1

                    if !passed && failFast then (failures2, ran + 1, Nil: List[Text])
                    else eventRun(tail, failures2, ran + 1)

                  outcome match
                    case EventStream.Outcome.Completed(exit) =>
                      val after: Model.State = model.state()
                      val suiteTotals: Doc.Totals = Documenting.totals(after) - beforeTotals
                      val suiteFatal: Boolean = after.fatals.size > before.fatals.size

                      // A suite reports failure (exit 1) when NOTHING was admitted: right
                      // when it is invoked alone, wrong when fume fans a kind filter
                      // (`--bench`) across every suite on the classpath — a suite with no
                      // benchmarks is not a failing suite.
                      val emptySelection: Boolean =
                        exit == 1 && suiteTotals.total == 0 && !suiteFatal

                      next(exit == 0 || emptySelection, suiteTotals)

                    case EventStream.Outcome.Failed(error) =>
                      consumerFailures.append((head, error))
                      next(false, Unset)

                    case EventStream.Outcome.Incompatible(theirs, ours) =>
                      Narration.announce
                        ( program.lay
                            ( t"the classpath was built against an incompatible Soundness; " +
                                t"using the legacy run" ):
                            program =>
                              t"${program.name} was built against an incompatible Soundness",
                          FumeBolts(FumeBolts.incompatible, 1) )

                      Narration.announce(t"  the suites' event schema is $theirs")
                      Narration.announce(t"  fume's is                   $ours")
                      (failures, ran, remaining)

                    case _ if program.present =>
                      Narration.announce
                        ( t"could not run $head: is what runs the program on the path?",
                          FumeBolts(FumeBolts.uninvocable) )

                      next(false, Unset)

                    case _ =>
                      Narration.announce:
                        t"the classpath predates event streaming; using the legacy run"

                      (failures, ran, remaining)

                case _ =>
                  (failures, ran, Nil: List[Text])

            // The REMOTE loop: the whole selection goes to the machine's worker, which runs
            // the suites and relays each one's event frames back; they fold into the same
            // model, board and journal as a local suite's, the schema fingerprint checked
            // here against fume's own Probably exactly as `EventStream` checks a local
            // suite's. Yields as `eventRun` does, with nothing left for the legacy loop.
            def remoteRun(machine: Machine): (Int, Int, List[Text]) =
              Narration.announce(t"connecting to ${machine.name} (${machine.hosts.join(t", ")})")

              // Each entry's digest and bytes: a directory is bundled into a jar first.
              def blob(path: Text): List[(Blobs.Entry, Data)] =
                List(unsafely(Blobs.prepare(path.as[Path on Linux], path)))

              type Blob = (Blobs.Entry, Data)

              val prepared: List[Blob] =
                classpath.entries.bind[List[Blob], Blob, List[Blob]]: entry =>
                  Classpaths.path(entry).lay(Nil: List[Blob])(blob(_))

              // Per-suite state as the frames arrive, in one object so the consumer task
              // captures a single reference rather than a set of mutable locals.
              val state: RemoteState = RemoteState(Documenting.totals(model.state()))

              def began(suite: Text): Unit =
                if !shown then Narration.announce(t"running $suite on ${machine.name}")
                Journal.began(journalId, suite)
                progress.begin(suite)
                state.suiteStarted = now()
                val before: Model.State = model.state()
                state.beforeTotals = Documenting.totals(before)
                state.beforeFatals = before.fatals.size
                model.enter(suite)
                state.current = suite
                state.expectingFingerprint = true
                state.incompatible = false
                state.writer = Runs.writer(journalId, number(suite))

              def frame(suite: Text, data: Data): Unit =
                state.writer.let(_.frame(data))

                if state.expectingFingerprint then
                  state.expectingFingerprint = false

                  if !Array.same(data, probably.Streamer.fingerprint) then
                    state.incompatible = true

                    Narration.announce
                      ( t"$suite was built against an incompatible Soundness; " +
                          t"its events cannot be read",
                        FumeBolts(FumeBolts.incompatible, 2) )

                    val ours: Text = probably.Streamer.fingerprint.serialize[Hex]
                    Narration.announce(t"  the suite's event schema is ${data.serialize[Hex]}")
                    Narration.announce(t"  fume's is                   $ours")
                else if !state.incompatible then
                  model.handle(probably.Streamer.read(data))
                  display.let(_.refresh())

              def ended(suite: Text, outcome: Text, exit: Int, detail: Text): Unit =
                val after: Model.State = model.state()
                val suiteTotals: Doc.Totals = Documenting.totals(after) - state.beforeTotals
                val suiteFatal: Boolean = after.fatals.size > state.beforeFatals
                val emptySelection: Boolean = exit == 1 && suiteTotals.total == 0 && !suiteFatal

                val passed: Boolean = outcome match
                  case Relay.completed => !state.incompatible && (exit == 0 || emptySelection)

                  case Relay.failed =>
                    Narration.announce
                      ( t"the worker's event consumer failed while $suite was running",
                        FumeBolts(FumeBolts.consumer, 1) )

                    detail.cut(t"\n").each: (line: Text) => Narration.announce(t"  $line")
                    false

                  case _ =>
                    Narration.announce
                      ( t"$suite cannot stream events, so the worker did not run it",
                        FumeBolts(FumeBolts.unstreamable) )

                    false

                state.writer.let(_.close())

                Journal.record
                  ( journalId, suite, passed, suiteTotals, state.suiteStarted,
                    eventsOf(suite, state.writer), captureOf(suite) )

                state.writer = Unset
                progress.end(suite)
                state.current = Unset
                state.ran += 1
                if !passed then state.failures += 1
                if !passed && failFast then state.stop = true

              val outcome: scala.Either[Peer.Error.Reason, Unit] =
                fume.Worker.service.exchange(machine):
                  session =>
                    val identity = session.peer.identity

                    Narration.announce:
                      t"running on ${machine.name}: ${identity.os} ${identity.arch}, " +
                        t"${identity.cores} cores, fume ${session.peer.version}"

                    session.send(Relay.Plan(prepared.map(_(0)), suites, args, maxLoad))

                    session.receive() match
                      case Channel.Frame.Message(Relay.Need(digests)) =>
                        val shipping: List[(Blobs.Entry, Data)] =
                          prepared.filter: (entry, _) => digests.has(entry.digest)

                        if !shipping.nil then
                          val bytes: Long = shipping.fold(0L): (sum, entry) => sum + entry(1).length

                          Narration.announce:
                            t"shipping ${shipping.size} of ${prepared.size} classpath entries " +
                              t"(${bytes/1024} KiB)"

                        shipping.each: (entry, data) =>
                          Blobs.supply(session, entry.digest, data)(Relay.Blob(_, _, _))

                        session.send(Relay.Start)

                        // Frames are consumed on their own task, so this thread can notice
                        // an abort and forward it while a receive blocks.
                        val consumer = async:
                          def recur(): Unit = session.receive() match
                            case Channel.Frame.Message(Relay.Began(suite)) =>
                              began(suite)
                              recur()

                            case Channel.Frame.Message(Relay.Frame(suite)) =>
                              session.receive() match
                                case Channel.Frame.Raw(data) =>
                                  frame(suite, data)
                                  recur()

                                case _ =>
                                  Narration.announce
                                    ( t"the connection to ${machine.name} was lost",
                                      FumeBolts(FumeBolts.remote, 1) )

                            case Channel.Frame.Message(Relay.Captured(suite, out, err)) =>
                              captures.append(Captures.Captured(suite, out, err))
                              recur()

                            case Channel.Frame.Message(Relay.Ended(suite, outcome, exit, detail)) =>
                              ended(suite, outcome, exit, detail)
                              recur()

                            case Channel.Frame.Message(Relay.Rejected(code, reason)) =>
                              Narration.announce
                                ( t"${machine.name} rejected the run: $reason",
                                  FumeBolts.rejected(code) )

                            case Channel.Frame.Message(Relay.Done) =>
                              ()

                            case Channel.Frame.Closed =>
                              Narration.announce
                                ( t"the connection to ${machine.name} was lost",
                                  FumeBolts(FumeBolts.remote, 1) )

                            case _ =>
                              recur()

                          recur()

                        def drained(): Boolean =
                          scala.caps.unsafe.unsafeAssumeSeparate:
                            safely(consumer.await(0.05*Second)).present

                        def spin(): Unit =
                          if !drained() then
                            if (watch.interrupted || state.stop) && !state.abortSent then
                              state.abortSent = true
                              session.send(Relay.Abort)

                            spin()

                        spin()

                      case Channel.Frame.Message(Relay.Rejected(code, reason)) =>
                        Narration.announce
                          ( t"${machine.name} rejected the run: $reason",
                            FumeBolts.rejected(code) )

                      case _ =>
                        Narration.announce
                          ( t"the connection to ${machine.name} was lost",
                            FumeBolts(FumeBolts.remote, 1) )

              outcome match
                case scala.Left(reason) =>
                  // Under fume's code for a connection which could not be made, carrying
                  // Pyrocosm's for the reason, `↯/f.31.8/f.8.1.<reason>`.
                  val code: fulminate.Bolt =
                    import errorDiagnostics.emptyDiagnostics
                    FumeBolts(FumeBolts.connection).carrying(Peer.Error(reason).bolt)

                  Narration.announce(Peer.explain(reason), code)

                  // A machine on the swarm which this one did not join holds no token for
                  // this one to present: runs go to the machine which invited.
                  reason match
                    case Peer.Error.Reason.NoToken(_) =>
                      Narration.announce:
                        t"  this machine holds no token for ${machine.name}; `fume hub join` it"

                    case _ => ()

                case _ => ()

              // A suite left open by a lost connection is recorded as failed.
              state.current.let: suite =>
                state.writer.let(_.close())
                Journal.record(journalId, suite, false, Unset, state.suiteStarted, Unset, false)
                progress.end(suite)
                state.ran += 1
                state.failures += 1

              (state.failures, state.ran, Nil: List[Text])

            // The streaming decision is made ONCE per classpath: by the listing pass when it
            // ran, otherwise by the first suite of the run. Whichever way, the event suites'
            // report renders first and the tail runs legacy.
            def carried(): (Int, Int, Optional[Doc.Totals]) =
              if machine.present then
                val (failures, ran, _) =
                  gated(machine.let(remoteRun(_)).or((0, 0, Nil: List[Text])))

                val document = Documenting.document(model.state())

                display.let: display =>
                  if Server.serving then
                    display.refresh(force = true)
                    Server.detach(journalId, title, display, Captures.blocks(captures.to(List)))
                  else
                    Server.forgo(journalId, title)

                captures.each: captured =>
                  if !captured.empty then
                    val kept: Text = Captures.record(captured).lay(t"not kept"): path =>
                      t"kept in ${path.encode}"

                    Narration.announce:
                      t"${captured.suite} printed ${captured.lines} lines outside its report; " +
                        t"$kept"

                val totals: Optional[Doc.Totals] =
                  if ran == 0 then Unset else
                    if watch.interrupted then Narration.announce(stopped())
                    Fume.report(Blocks.report(document, manner), manner, renderer)
                    document.totals

                (failures, ran, totals)
              else if legacyFork then
                gated(())
                val (failures, ran) = legacyRun(suites, 0, 0)
                (failures, ran, Unset)
              else if listed == false then
                // A legacy suite prints its own report as it runs, which a board would hide:
                // only the wait for the load is behind one.
                Narration.announce(t"the classpath cannot stream test events; using the legacy run")
                gated(())
                val (failures, ran) = legacyRun(suites, 0, 0)
                (failures, ran, Unset)
              else
                // Coverage is read from the one classloader every suite of the run streams
                // through; a Probably too old to share one is too old to record any.
                val covering: Boolean =
                  coverage.present && shared.present && fume.Coverage.activate(loader)

                val (failures, ran, rest) = gated(eventRun(suites, 0, 0))

                val document = Documenting.document(model.state())

                // The dashboard keeps a finished run's report; a run nobody is serving has
                // no need of one more full paint of the board.
                display.let: display =>
                  if Server.serving then
                    display.refresh(force = true)
                    Server.detach(journalId, title, display, Captures.blocks(captures.to(List)))
                  else
                    Server.forgo(journalId, title)

                // A suite's stray output is a line in the report, not the output itself:
                // the log has that, and the terminal has just been the board's.
                captures.each: captured =>
                  if !captured.empty then
                    val kept: Text = Captures.record(captured).lay(t"not kept"): path =>
                      t"kept in ${path.encode}"

                    Narration.announce:
                      t"${captured.suite} printed ${captured.lines} lines outside its report; " +
                        t"$kept"

                consumerFailures.each: (suite, error) =>
                  // Written to a file first: the terminal may be mid-repaint, and a trace
                  // on stderr inside the alternate buffer is lost when the board closes.
                  import codepages.utf8Codepage
                  import temporaryDirectories.systemTemporaryDirectory

                  val trace: Text = error.stackTrace.show

                  val path: Optional[Path on Linux] = safely:
                    val file: Path on Linux = temporaryDirectory[Path on Linux] / "fume-failure.log"
                    file.write(trace)
                    file

                  // A coded error the consumer threw is carried by the failure's own code.
                  val code: fulminate.Bolt = error match
                    case error: fulminate.Error =>
                      FumeBolts(FumeBolts.consumer, 2).carrying(error.bolt)

                    case _ =>
                      FumeBolts(FumeBolts.consumer, 2)

                  Narration.announce
                    ( t"the event consumer failed while $suite was running; the suite was stopped",
                      code )

                  path.let: path =>
                    Narration.announce(t"the stack trace is in ${path.encode}, and follows:")

                  trace.cut(t"\n").each: (line: Text) => Err.println(line)

                val totals: Optional[Doc.Totals] =
                  if ran == 0 then Unset else
                    if watch.interrupted then Narration.announce(stopped())
                    Fume.report(Blocks.report(document, manner), manner, renderer)
                    document.totals

                // What each test reached, below the report of how each fared, and kept with
                // the run.
                coverage.let: plan =>
                  if !covering
                  then Narration.announce(t"the suites' Probably recorded no coverage for this run")
                  else
                    val record: fume.Coverage.Record =
                      fume.Coverage.Record(plan.subjects, fume.Coverage.drain(loader))

                    fume.Coverage.report(record).each(Out.println(_))

                    Runs.cover(journalId, fume.Coverage.serialize(record)).let: path =>
                      Narration.announce(t"coverage is recorded in $path")

                val (failures2, ran2) =
                  if rest.nil then (failures, ran) else legacyRun(rest, failures, ran)

                (failures2, ran2, totals)

            // A run which throws is ended as it is thrown: left in the journal, it would be a
            // run in flight, and a job running, for as long as the daemon lived.
            val result: (Int, Int, Optional[Doc.Totals]) =
              try carried() catch case error: Throwable =>
                settled() = true
                Journal.finish(journalId, Journal.Outcome.Aborted, Unset)
                Server.close(journalId)
                throw error

            val (failures, ran, totals) = result
            settled() = true

            val outcome: Journal.Outcome =
              if timedOut() then Journal.Outcome.TimedOut
              else if watch.interrupted then Journal.Outcome.Aborted
              else if failures == 0 then Journal.Outcome.Passed
              else Journal.Outcome.Failed

            // The job is left saying how far the run got, which it was last told half a second
            // ago at most.
            Journal.progress(journalId, Blocks.progress(model.state(), progress))
            Journal.finish(journalId, outcome, totals)
            Server.close(journalId)

            // What this run taught about its suites, for the next run's forecast.
            Journal.completed.seek(_.id == journalId).let: run =>
              Forecasts.save(source, run.record.suites, Forecasts.directory)

            // The banner renders over the aggregate of every event-run suite; when every
            // suite ran legacy (each rendered its own report already), only the summary
            // line prints. An interrupted run's is of a part of the run, and says so.
            totals.let(Blocks.verdict(_, watch.interrupted)).let(Fume.report(_, manner, renderer))

            // `0 of 0 suites passed` would read like a clean run; nothing ran at all. This
            // is the shape of an abort — Ctrl+C at the load gate, or before the first suite
            // began — and of a selection that admitted no suite.
            // The line opens with the run's name, by which it is asked after from here on.
            val tally: Text =
              if ran == 0 then t"no tests were run" else t"${ran - failures} of $ran suites passed"

            Narration.conclude(Journal.name(journalId).lay(tally) { name => t"$name: $tally" })

            // Last, so that it is the line a CI log ends on.
            if timedOut()
            then Narration.announce
              ( t"the run did not finish within ${Budget.show(deadline.or(0L))}",
                FumeBolts(FumeBolts.timedOut) )

            // A deadline which passed interrupts the run too, but is its own ending.
            if timedOut() then RunTimedOut
            else watch.outcome(if failures == 0 then Exit.Ok: Exit else Tool.Failed)

        case _ =>
          Narration.announce
            ( t"at least one --classpath must be specified", FumeBolts(FumeBolts.noClasspath) )

          Tool.Missing

  arguments match
    // `fume -<flag>…` — a leading flag that `Fume.standard` did not consume (`--version` and
    // `--help` are handled there, before this dispatch is reached). The first word is a FLAG
    // (`head` begins with `-`), which cannot be a subcommand, so it belongs to what a bare
    // `fume` does, which is to run: `fume -c x.jar` is `fume run -c x.jar`, and a flag `run`
    // does not take is refused as `run` refuses it.
    //
    // It is matched FIRST so that, when the word being completed is a flag, the subcommand
    // patterns below are never evaluated. Matching a `Subcommand` also SUGGESTS it, and a
    // suggestion at the cursor takes precedence over the flag list (`Completion`'s
    // `cursorSuggestions` wins over `flagSuggestions`) — so trying the subcommands first
    // would leave `fume --ver<TAB>` offering `run`/`list`/`watch`/`serve` and no flags at
    // all. Ordering costs nothing at run time: a subcommand never begins with `-`, so no
    // invocation changes meaning.
    case Argument(head) :: _ if head.starts(t"-") =>
      runSelection(arguments)

    // `fume run [-c CLASSPATH] [-s SUITE] [--test|--bench|--stress|--profile] [--fail-fast]
    // [TERMS…]` — run every test, benchmark, stress test and profile admitted by the
    // selection. The non-flag TERMS are raw Probably selection terms (6-hex-digit ids,
    // monikers, name and path globs, `kind:` terms, and axis constraints such as
    // `parser=jacinta`, `N=4..64` or `'N<32'` — the `<`/`>` forms need shell quoting),
    // forwarded to each suite as written, but for a scoped path (`threads/0a48bc`), which
    // fume resolves to the ids it leads to (`Index#resolve`); fume otherwise only prepends
    // the `kind:` terms derived from the kind switches.
    case ui.Run() :: rest =>
      runSelection(rest)

    // `fume list [-c CLASSPATH] [-s SUITE] [--test|--bench|--stress|--profile] [TERMS…]` —
    // enumerate, without running anything, the tests admitted by the selection, in
    // `probably.Suite`'s `--list` format: `<6-hex-id>  <kind>  <slash/joined/path>`, one per
    // line. With `--axes`, two more columns follow — the tags, and the axes with the values
    // (or bounds) the selection admits — from each suite's streamed schedule; with `--tags`,
    // the distinct tags across the selection with how many tests carry each.
    case ui.List() :: rest =>
      val classpath: Optional[LocalClasspath] = classpathSetting()
      val suite: Prospective[Text] = suiteFlag(classpath)
      val kinds: List[Text] = selectedKinds + kindSetting().lay(Nil: List[Text])(List(_))
      val terms: List[Text] = selectionTerms(rest)
      val raw: List[Text] = rest.map { (argument: Argument) => argument() }
      val words: List[Text] = Selection.words(raw, terms)
      val tags: Prospective[Repeated] = tagFlag(classpath)
      val axes: Prospective[Repeated] = axisFlag(classpath, words)
      val excludes: Prospective[Repeated] = excludeFlag(classpath)
      val showAxes: Boolean = ui.Axes().present
      val showTags: Boolean = ui.Tags().present
      val scan: Boolean = ui.Scan().present
      val fork: Boolean = ui.Fork().present
      val unknown: List[Text] = rest.strays(listOptions)

      completeTerms(classpath, rest)

      ambient:
        classpath match
          case _ if !unknown.nil =>
            Fume.misuse(t"fume list [options] [terms...]", unknown)

          case classpath: LocalClasspath =>
            val suites: List[Text] = selectSuites(classpath, suite())

            if suites.nil then
              Narration.announce
                ( t"no test suites were found on the classpath", FumeBolts(FumeBolts.noSuites) )

              NoSuites
            else
              val selectionArgs: List[Text] =
                Suites.index(classpath).resolve:
                  Selection.lower
                    ( kinds,
                      tags().lay(Nil: List[Text])(_.values),
                      axes().lay(Nil: List[Text])(_.values),
                      excludes().lay(Nil: List[Text])(_.values),
                      terms )

              // The listing is read from the classpath's index of tests when it covers
              // every suite asked for, so that nothing is run to make it: the index has
              // every test's place, kind, moniker and tags. A test's axes are not in it,
              // nor a test declared only as its suite runs, so `--axes` and `--scan` list
              // by running each suite's body, as a classpath with no index always does.
              val index: Index = Suites.index(classpath)
              val indexed: Boolean = !scan && !showAxes && !fork && suites.all(index.knows(_))

              if indexed then
                val tests: List[Index.Test] =
                  suites.bind[List[Index.Test], Index.Test, List[Index.Test]]: suite =>
                    index.tests(suite).filter(Index.admits(_, selectionArgs))

                if showTags then
                  tests.flatMap(_.tags).distinct.each: tag =>
                    Out.println(t"$tag  ${tests.count(_.tags.has(tag))}")
                else
                  val listing: List[Text] = tests.map(_.listing)
                  listing.each: line => Out.println(t"$line")

                val unlisted: Int =
                  tests.count(_.dynamic) +
                    suites.fold(0): (count, suite) => count + index.open(suite)

                if unlisted > 0 then
                  Narration.announce:
                    t"$unlisted declarations name their tests only as the suite runs; " +
                      t"`fume list --scan` runs the suites to list them"

                Exit.Ok: Exit
              else if showAxes || showTags || scan then
                // A suite that cannot stream its schedule lists as text: ids and paths,
                // with no tags or axes to show.
                val schedule: List[Suites.Scheduled] =
                  suites.bind[List[Suites.Scheduled], Suites.Scheduled, List[Suites.Scheduled]]:
                    suite => Suites.fetch(classpath, suite, selectionArgs)

                if showTags then
                  schedule.flatMap(_.tags).distinct.each: tag =>
                    Out.println(t"$tag  ${schedule.count(_.tags.has(tag))}")

                if showAxes then
                  schedule.each: test =>
                    val kind: Text = if test.kind == t"check" then t"test" else test.kind
                    val tags: Text = if test.tags.nil then t"-" else test.tags.join(t",")
                    val path: Text = test.ref.path.join(t"/")
                    val axes = Suggest.axesText(test.axes)
                    Out.println(t"${test.ref.id}  $kind  $path  $tags  $axes")

                // `--scan` alone: the lines an indexed listing prints, from the run.
                if !showTags && !showAxes then
                  schedule.each: test =>
                    val kind: Text = if test.kind == t"check" then t"test" else test.kind
                    Out.println(t"${test.ref.id}  $kind  ${test.ref.path.join(t"/")}")

                Exit.Ok: Exit
              else
                val args: List[Text] = t"--list" :: selectionArgs

                def recur(remaining: List[Text], failed: Boolean): Boolean = remaining match
                  case head :: tail =>
                    recur(tail, !invokeSuite(classpath, head, args, fork) || failed)

                  case _ =>
                    failed

                if recur(suites, false) then Tool.Failed else (Exit.Ok: Exit)

          case _ =>
            Narration.announce
              ( t"at least one --classpath must be specified", FumeBolts(FumeBolts.noClasspath) )

            Tool.Missing

    // `fume watch …` — as `run`, but watch the OUTPUT jars named by `--classpath` (something
    // else does the compiling) and rerun the selection whenever one changes.

    // `fume mcp` — where the MCP server is: the daemon serves it for as long as it lives, so
    // there is nothing to start.
    case ui.Mcp() :: rest =>
      val unknown: List[Text] = rest.strays(serviceOptions)
      val surplus: Boolean = !rest.operands(valued).nil

      ambient:
        // On a port of its own the server is at that port; with none (`mcp-port 0`) it is a
        // mount of the daemon, which the machine's hub answers for at its origin: on the port
        // the hub says it serves, and on its usual one if it has still not said. The service
        // is started with the daemon, and the hub linked to, which the first invocation may
        // have only just done: both are waited for briefly before the address is said, or
        // the server is said not to be served.
        def mounted: Boolean = pyrocosm.Presence.shared.mounts().has(pyrocosm.Mount.mcp)

        def origin: Optional[Int] =
          pyrocosm.Swarm.of(Fume.name).let: swarm =>
            pyrocosm.Presences.hub(swarm.nodes(), swarm.node)

        def address(tries: Int): Optional[Text] = fume.McpServer.service.bound match
          case port: Int =>
            t"http://localhost:$port/mcp"

          case _ =>
            val hub: Optional[Int] = if mounted then origin else Unset

            hub.let { port => t"http://localhost:$port/mcp" }.or:
              if tries > 0 then
                snooze(0.1*Second)
                address(tries - 1)
              else if mounted then t"http://localhost:${pyrocosm.Ports.hub}/mcp"
              else Unset

        if !unknown.nil || surplus then Fume.misuse(t"fume mcp", unknown)
        else
          // Where it is served is what was asked, and is said on standard output.
          address(50) match
            case address: Text =>
              Narration.conclude(t"serving MCP at $address while the daemon runs")

              // A server on a port of its own is at the hub's origin as well; one with none
              // has just been said to be there.
              Narration.conclude:
                if mounted then t"that is the machine's Pyrocosm hub, which serves every tool's"
                else t"the machine's Pyrocosm hub serves it with every tool's, at its own /mcp"

            case _ =>
              Narration.announce(t"the MCP server is not being served: its port could not be taken")

          Exit.Ok: Exit

    // `fume listen [--listen-port]` — accept runs from controllers on other machines until
    // Ctrl+C, as the daemon does for as long as it lives when a config says `listen`. The
    // listener is advertised on the swarm, so a machine which has joined this one finds it by
    // name; `fume hub invite` is how it joins.
    case ui.Listen() :: rest =>
      // The listener's port, and the reader of everything else it declares, whose flags are
      // read here, while the command line is there to read. A port which is not one is
      // refused, where it used to be taken for the default.
      val port: Tool.Ported = Fume.port(ui.ListenPort)
      Fume.declare()
      val settings: Text -> Optional[Text] = Fume.reader(fume.Worker.service)
      val unknown: List[Text] = rest.strays(listenOptions)
      val surplus: Boolean = !rest.operands(valued).nil

      ambient:
        import probates.cancelProbate

        safely(Peer.identity) match
          case _ if !unknown.nil || surplus =>
            Fume.misuse
              ( t"fume listen [--listen-port <port>] [--listen-token <token>] " +
                  t"[--capability <words>]",
                unknown )

          case _ if !port.valid =>
            Fume.misported(port)

          case identity: Peer.Identity =>
            val number: Int = port.number.or(Relay.port)
            Narration.announce(t"this machine's identity is ${Peer.render(identity.fingerprint)}")
            Narration.announce(t"listening for fume controllers on port $number (Ctrl+C to stop)")

            Narration.announce:
              t"`fume hub invite` here admits another machine, which then runs with --machine"

            Runs.locate()

            val stopped: Atomic[Boolean] = Atomic(false)

            // Vouched pure for the task, as above.
            val serve: () -> Unit =
              scala.caps.unsafe.unsafeAssumePure:
                () => Fume.run(fume.Worker.service, number, settings)

            async:
              try serve() finally stopped() = true

            Attend.until(stopped())(())
            fume.Worker.service.stop()
            Narration.announce(t"the listener has stopped")
            Exit.Ok: Exit

          case _ =>
            Narration.announce
              ( t"this machine's identity could not be created; is `keytool` available?",
                FumeBolts(FumeBolts.identity) )

            Tool.RemoteFailed

    case ui.Watch() :: rest =>
      val classpath: Optional[LocalClasspath] = classpathSetting()
      val suite: Prospective[Text] = suiteFlag(classpath)
      val kinds: List[Text] = selectedKinds
      val failFast: Boolean = ui.FailFast().or(false)
      val unknown: List[Text] = rest.strays(watchOptions)

      ambient:
        classpath match
          case _ if !unknown.nil =>
            Fume.misuse(t"fume watch [options]", unknown)

          case classpath: LocalClasspath =>
            Fume.unimplemented(t"fume watch")

          case _ =>
            Narration.announce
              ( t"at least one --classpath must be specified", FumeBolts(FumeBolts.noClasspath) )

            Tool.Missing

    // A bare `fume` runs: the workspace's `.pyrocosm/fume/config.tel` supplies the
    // classpath, so the zero-argument invocation is the everyday one.
    case Nil =>
      runSelection(List())

    // Any other first word is a subcommand Fume does not have.
    case _ =>
      usage()

// Each command's body is given to `ambient`, which is where its `Stdio` is from: the
// invocation's, plain where its output is not a terminal or `NO_COLOR` is set, and sealed as
// the pure `Stdio` which `Out.println` and `Err.println` demand under capture checking. With it
// come the invocation's `Console`, `Environment` and `WorkingDirectory`, sealed the same way,
// and the invocation itself, so `run` and `list` resolve their flags in it and `listen` traps
// an interrupt. What a command was asked for is printed on standard output, and everything
// said about it — progress, a failure, a command line not understood — on standard error.

// Reads `--classpath`, with its operand completing as a PATHNAME: `Discoverable` now receives
// the partially-typed operand text (soundness#1859), so completion delegates to
// `Pathname.complete` — tilde expansion, resolution against the invocation's working
// directory, and descent into a directory as it is typed, exactly as a positional path
// argument completes.
//
// The classpath is a list of paths, read by Pyrocosm's rules for one (`Tool#paths`). One source
// gives the whole list: the flag, the property or the variable, as ':'-separated entries, in
// place of what a file configures, and the project's file in place of the user's. And a
// relative entry means a different place by where it was written: under the directory the
// command was run in if the invocation wrote it, and under the project's root if a
// configuration file did, so that a project's `classpath` names the same jar wherever in the
// project fume is run.
private def classpathSetting()
  ( using cli: Cli, interpreter: Interpreter, configurator: Configurator, environment: Environment )
:   Optional[LocalClasspath] =

  // Only the (pure) directory name is captured by the lambda below, not the `Cli` capability
  // itself, which a pure `Discoverable` may not close over.
  val workingDirectory: Text = cli.workingDirectory.directory()
  given wd: WorkingDirectory = () => workingDirectory
  val pathnames: Text is Discoverable = (operand, tab) => Pathname.complete(operand, tab)

  val project: Tool.Project = Fume.project(workingDirectory)

  // Each entry, now absolute, has its `*` globs expanded (`Suites.expand`), so that flags,
  // environment variables and configuration values all accept e.g.
  // `out/*/test/assembly.dest/out.jar`. An entry ending `.jar` is a jar, anything else a
  // directory.
  Fume.list(ui.Classpath, pathnames).let: (listed: Tool.Sourced[List[Text]]) =>
    val expanded: List[Text] =
      project.paths(listed).bind[List[Text], Text, List[Text]]: (path: Path on Linux) =>
        Suites.expand(workingDirectory, path.encode)

    LocalClasspath(expanded.map(Classpaths.entry(_))*)

// Reads `--suite` as a `Prospective` handle (its value resolves now, in the pure section, but
// is only USED inside `execute`), offering the suites discovered on the (already-read)
// classpath as its tab-completions: `fume run -c out.jar -s <TAB>` completes real suite class
// names. Discovery reads the services index as text and loads no classes, so it is safe (and
// fast enough) to run in completion mode; an absent or unbuilt classpath simply suggests
// nothing.
private def suiteFlag(classpath: Optional[LocalClasspath])(using Cli, Interpreter)
:   Prospective[Text] =

  given discoverable: (Text is Discoverable) = (_, _) =>
    classpath.lay(List()): cp => Suites.discover(cp).map(Suggestion(_))

  ui.Suite()

// The machines declared to this invocation: fume's repository configuration, then the user's,
// then the shared `~/.config/pyrocosm/machines.tel`, a name's first declaration winning. Read
// eagerly, in the pure section, so `--machine` can complete to the names without a lambda
// having to capture the environment.
private def machines()(using cli: Cli, environment: Environment): List[Machine] =
  Swarming.machines(Fume, cli.workingDirectory.directory())

private object Executor:
  // Everywhere a run can be sent: each machine on the swarm whose fume daemon is listening
  // for runs, and then each declared in a `machine` block whose name the swarm did not offer.
  //
  // A machine on the swarm is reached by what its node advertises — its addresses, nearest
  // first, its `listen` port and its identity — and by the token a `fume hub join` recorded
  // for it, under the name it was joined as. A machine which joined THIS one instead
  // advertises itself too, under its hostname, but granted this one no token, which the run
  // reports when it is chosen. A declaration of the same identity lends its name and token to
  // the advertised machine, so a box declared by hand and later joined is one machine.
  //
  // Which machines those are is the listener's own to say (`PeerService#offers`), as it is for
  // every tool's; how each is described is Fume's.
  def all(known: List[Machine]): List[Executor] =
    def describe(advert: Advert): Text =
      val load: Text = advert.load.lay(t""): load =>
        val hundredths: Long = (load*100.0).toLong
        t", load ${(hundredths/100).show}.${(hundredths%100/10).show}${(hundredths%10).show}"

      t"${advert.os} ${advert.arch}, ${advert.cores.show} cores$load; fume ${advert.node.version}"

    fume.Worker.service.offers(known).map: offer =>
      Executor
        ( offer.machine,
          offer.advert.lay(t"declared in a machine block; not on the swarm")(describe(_)) )

// A machine a selection can be sent to, and how its completion describes it.
private case class Executor(machine: Machine, description: Text)

// Reads `--machine`, its operand completing to the names of the machines a run can be sent
// to, each described by what its node advertises.
private def machineSetting(executors: List[Executor])(using Cli, Interpreter, Configurator)
:   Optional[Text] =

  given discoverable: (Text is Discoverable) =
    (_, _) => executors.map: executor => Suggestion(executor.machine.name, executor.description)

  ui.Machine()

// Reads `--kind`, its operand completing to the kind names, comma-continued.
private def kindSetting()(using Cli, Interpreter, Configurator): Optional[Text] =
  given discoverable: (Text is Discoverable) = (operand, _) => Suggest.kinds(operand)
  ui.Kind()

// Reads `--tag`, its operand completing to the tags on the classpath, comma-continued. Like
// every completion below, the schedule is consulted LAZILY — `Discoverable#discover` runs only
// when this operand is the word being completed — and served from the daemon's cache.
private def tagFlag(classpath: Optional[LocalClasspath])(using Cli, Interpreter)
:   Prospective[Repeated] =

  given discoverable: (Repeated is Discoverable) = (operand, _) =>
    classpath.lay(List()): cp => Suggest.tags(operand, Suites.cached(cp))

  ui.Tag()

// Reads `--axis`, its operand completing to the axes of the tests the other arguments
// (`words`, already lowered) identify, then to the values of the axis once its `=` is typed.
private def axisFlag(classpath: Optional[LocalClasspath], words: List[Text])(using Cli, Interpreter)
:   Prospective[Repeated] =

  given discoverable: (Repeated is Discoverable) = (operand, _) =>
    classpath.lay(List()): cp => Suggest.axes(operand, words, Suites.axial(cp, words))

  ui.Axis()

// Reads `--exclude`, whose operand is any selection term and completes as a positional one.
private def excludeFlag(classpath: Optional[LocalClasspath])(using Cli, Interpreter)
:   Prospective[Repeated] =

  given discoverable: (Repeated is Discoverable) = (operand, _) =>
    classpath.lay(List()): cp => Suggest.terms(operand, Suites.catalogue(cp).tests)

  ui.Exclude()

// Reads `--coverage`, its operand completing to the packages, classes and source files of the
// classpath, a level at a time, from the daemon's cached census of it.
private def coverageFlag(classpath: Optional[LocalClasspath])(using Cli, Interpreter)
:   Prospective[Repeated] =

  given discoverable: (Repeated is Discoverable) = (operand, _) =>
    classpath.lay(List()): cp => Suggest.coverage(operand, fume.Coverage.cached(cp))

  ui.Coverage()

// Registers the completion of every positional selection term: the focused word completes to
// what is NAMED on the classpath — the monikers of its suites, groups and tests — and, once
// something of it is typed, to the ids which begin with that too; within a scope (`threads/`),
// to what is below it. All from the daemon's cached index. Discovery is lazy: the update thunk
// runs only when the focused word is a term, so ordinary invocations never pay for the listing.
private def completeTerms(classpath: Optional[LocalClasspath], rest: List[Argument])(using Cli)
:   Unit =

  classpath.let: cp =>
    rest.operands(valued).each: argument =>
      summon[Cli].suggest(argument, Suggest.terms(argument(), Suites.catalogue(cp).tests), t"", t"")

// The raw Probably selection terms: every argument after the subcommand that is neither an
// option nor the value of one which takes a value, as Pyrocosm's `operands` tells them apart.
// This does NOT interpret the terms — they are forwarded verbatim to each suite — it only
// separates them from fume's own flags.
private def selectionTerms(rest: List[Argument]): List[Text] =
  rest.operands(valued).map: (argument: Argument) => argument()

// The suites the selection admits: those on the classpath the terms reach (every suite, for
// no terms), narrowed to `--suite` when given. Empty means nothing to run.
private def selectSuites(classpath: LocalClasspath, suite: Optional[Text], terms: List[Text] = Nil)
:   List[Text] =

  val all: List[Text] = Suites.reached(classpath, terms)
  suite.lay(all): chosen => all.filter(_ == chosen)

// Runs one suite in a fresh JVM — `java -cp <classpath> <suite> <terms…>` — forwarding its
// output and saying whether it passed, which is an exit status of 0. The `java` executable is
// the daemon's own (`java.home`), so no PATH lookup is involved. The JVM is killed if `abort`
// turns true before it exits — on Ctrl+C, or when the run's `--timeout` passes.
private def forkSuite
  ( classpath: LocalClasspath, suite: Text, args: List[Text], abort: () => Boolean, run: Text )
  ( using Stdio, WorkingDirectory, Monitor, Environment )
:   Boolean =

  val java: Text =
    safely(System.properties.java.home[Text]()).lay(t"java"): home => t"$home/bin/java"

  safely:
    // In a temporary directory of the suite's own, deleted once its JVM has exited.
    Scratches.lend: (scratch, environment) =>
      given Environment = environment
      val tmpdir: Text = t"-Djava.io.tmpdir=$scratch"
      val native: Text = Scratches.nativeAccess
      val job = sh"$java $tmpdir $native -cp ${classpath()} $suite $args".fork[Text]()
      // The suite's own JVM is a process of the run, for as long as it lives.
      Server.fork(run, job.pid.value)

      val output: Text =
        try
          while job.alive && !abort() do snooze(0.1*Second)
          if job.alive then job.abort()
          job.await()
        finally Server.unfork(run)

      Out.print(output)
      job.exitStatus() == Exit.Ok

  . or:
      Narration.announce(t"could not invoke $suite", FumeBolts(FumeBolts.uninvocable))
      false

// Runs one suite the LEGACY way: in-process through `Suite#invoke` (the suite renders its
// own report), falling back to a forked JVM when even that is unavailable. This remains the
// whole story for `--fork` and for `--list`, whose selection the event protocol deliberately
// rejects (the stable text output belongs to the legacy path).
private def invokeSuite
  ( classpath: LocalClasspath,
    suite:     Text,
    args:      List[Text],
    fork:      Boolean,
    abort:     () => Boolean = () => false,
    run:       Text          = t"" )
  ( using Stdio, WorkingDirectory, Monitor, Environment )
:   Boolean =

  if fork then forkSuite(classpath, suite, args, abort, run)
  else
    // The suite renders its own report through the JVM's streams; here they are the terminal's.
    Stdio.divert(summon[Stdio])(Suites.invoke(classpath, suite, args)).or:
      Narration.announce(t"$suite could not be run in-process; running it in a separate JVM")
      forkSuite(classpath, suite, args, abort, run)

// A first word which is no subcommand: the usage every tool prints, on standard error.
private def usage()(using Cli, Resident): Execution =
  ambient(Fume.usage(List(ui.Run, ui.List, ui.Watch, ui.Listen, ui.Mcp)))

// The controller's view of a remote run as its frames arrive: which suite is open, what the
// model held before it, and the tallies. One object, so the consuming task captures a single
// reference. Its fields are written by the consumer and read by the invocation thread after
// the consumer has finished (or, for `stop` and `abortSent`, polled), which the `@volatile`s
// make safe.
private final class RemoteState(totals: Doc.Totals):
  @scala.caps.unsafe.untrackedCaptures
  @volatile var failures: Int = 0

  @scala.caps.unsafe.untrackedCaptures
  @volatile var ran: Int = 0

  @scala.caps.unsafe.untrackedCaptures
  @volatile var current: Optional[Text] = Unset

  @scala.caps.unsafe.untrackedCaptures
  @volatile var suiteStarted: Instant over Unix = now()

  @scala.caps.unsafe.untrackedCaptures
  @volatile var beforeTotals: Doc.Totals = totals

  @scala.caps.unsafe.untrackedCaptures
  @volatile var beforeFatals: Int = 0

  @scala.caps.unsafe.untrackedCaptures
  @volatile var expectingFingerprint: Boolean = true

  @scala.caps.unsafe.untrackedCaptures
  @volatile var incompatible: Boolean = false

  @scala.caps.unsafe.untrackedCaptures
  @volatile var stop: Boolean = false

  @scala.caps.unsafe.untrackedCaptures
  @volatile var abortSent: Boolean = false

  // The open suite's frame file in the run directory.
  @scala.caps.unsafe.untrackedCaptures
  @volatile var writer: Optional[Runs.Writer] = Unset
