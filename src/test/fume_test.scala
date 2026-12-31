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

import codepages.utf8Codepage
import dysasymptotics.linearSize
import filesystemBackends.javaBaseFilesystem
import logging.silentLogging
import probably.TestEvent
import pyrocosm.{Block, Inline}
import strategies.throwUnsafely
import systems.javaBaseSystem
import temporaryDirectories.systemTemporaryDirectory

object Tests extends Suite(m"Fume tests"):
  // The tag plane's `Nominative`, in scope by name for the `n"…"` tag literal below, whose
  // plane inference searches lexical scope (a wildcard import brings no givens). Exported, not
  // imported: the literal's macro leaves no reference to the given in its expansion, so the
  // compiler would report the import unused; and the literal must stay a literal, since the
  // beneficence plugin reads a test's tags from the source text.
  export soundness.taggingNominative

  // A `Suite` has no `main` of its own, but a host that cannot read this jar's event schema
  // falls back to forking `java -cp <classpath> fume.Tests <terms…>`, so one is provided here;
  // the terms arrive newline-separated, as `Suite#invoke` expects them.
  // `scala.Array`, not proscenium's: this is the JVM's own `main` signature.
  def main(args: scala.Array[String]): Unit =
    val builder = StringBuilder()
    var index = 0

    while index < args.length do
      if index > 0 then builder.append("\n")
      builder.append(args(index))
      index += 1

    runSuite(builder.toString.tt)

  private def ref(id: Text, moniker: Optional[Text], path: List[Text]): TestEvent.Ref =
    TestEvent.Ref(id, path.last.or(t""), moniker, path, t"", 0)

  private def axis
    ( label: Text, domain: Text, values: List[Text], emergent: Boolean = false,
      least: Optional[Double] = Unset, most: Optional[Double] = Unset )
  :   TestEvent.AxisSchedule =

    TestEvent.AxisSchedule(label, domain, emergent, values, least, most)

  // A classpath's schedule as `Suites.cached` would yield it: a biaxial benchmark, a plain
  // check without a moniker, a stress sweep with a bounded emergent axis, and a decimal spread.
  private val schedule: List[Suites.Scheduled] =
    List
      ( Suites.Scheduled
          ( ref(t"a1b2c3", t"parseJson", List(t"jacinta", t"parseJson")),
            t"bench",
            List(t"slow"),
            List(axis(t"N", t"integral", List(t"4", t"8", t"64")),
                 axis(t"parser", t"discrete", List(t"jacinta", t"circe"))) ),
        Suites.Scheduled
          ( ref(t"d4e5f6", Unset, List(t"jacinta", t"a plain test")), t"check", Nil, Nil ),
        Suites.Scheduled
          ( ref(t"0a0b0c", t"sweep", List(t"turbulence", t"sweep")),
            t"stress",
            List(t"slow", t"heavy"),
            List(axis(t"N", t"integral", Nil, emergent = true, least = 2.0, most = 16.0)) ),
        Suites.Scheduled
          ( ref(t"fff000", t"ratio", List(t"maths", t"ratio")),
            t"check",
            Nil,
            List(axis(t"x", t"decimal", List(t"0.5", t"1.5"))) ) )

  // A small tree of suites and tests, as `Model` sees it: a root suite with a test of its own
  // declared before two sub-suites of one test each.
  private val root   = ref(t"ffffff", Unset, List(t"root"))
  private val suiteA = ref(t"aaaaaa", Unset, List(t"root", t"A"))
  private val suiteB = ref(t"bbbbbb", Unset, List(t"root", t"B"))
  private val testX  = ref(t"000001", Unset, List(t"root", t"x"))
  private val testA1 = ref(t"000002", Unset, List(t"root", t"A", t"a1"))
  private val testB1 = ref(t"000003", Unset, List(t"root", t"B", t"b1"))
  private val passed = TestEvent.Outcome(t"pass", 1L, Unset)

  private def paths(state: Model.State): List[Text] =
    state.lines.map:
      case Model.Line.SuiteLine(ref)   => ref.path.join(t"/")
      case Model.Line.EntryLine(entry) => entry.ref.path.join(t"/")

  private def cores(suggestions: List[Suggestion]): List[Text] = suggestions.map(_.core)
  private def texts(suggestions: List[Suggestion]): List[Text] = suggestions.map(_.text)

  // A fresh project directory whose `.pyrocosm/fume/config.tel` holds `content`, with a nested
  // `sub/dir` to invoke from, so the upward search is exercised. Rooted in a unique temporary
  // directory per call.
  // A fresh, empty directory under the system's temporary directory.
  private def scratch(): Path on Linux =
    val uuid: Uuid = Uuid()(using capricious.Random.secure)
    val directory: Path on Linux = temporaryDirectory[Path on Linux] / uuid.show
    directory.create[Directory]()

  private def project(content: Text): Path on Linux =
    val root = scratch()
    val fumeDir = root / ".pyrocosm" / "fume"
    fumeDir.create[Directory](CreateFlag.Parents)
    val nested = root / "sub" / "dir"
    nested.create[Directory](CreateFlag.Parents)
    (fumeDir / "config.tel").write(content)
    nested

  // An instant by its epoch milliseconds, for the tests that fix their own clock.
  private def at(millis: Long): Instant over Unix = Instant.of[Unix](millis)

  // The user's config plays no part here: an empty environment has no `XDG_CONFIG_HOME` and
  // no `HOME`, so only the project's `.pyrocosm/fume/config.tel` is read.
  private def read(directory: Path on Linux, name: Text): Optional[Text] =
    given Environment = _ => Unset
    Fume.configurator(directory.encode).read(name)

  def run(): Unit =
    // The build writes `META-INF/pyrocosm/fume/version` into the client's resources: a
    // release's `X.Y.Z`, a snapshot's `X.Y.Z-<hex>`, or a development build's tree hash,
    // `-dirty` if uncommitted.
    test(m"the version is set"):
      Fume.version

    . assert(_.s.matches("^\\d+\\.\\d+\\.\\d+(-[0-9a-f]{12}(-dirty)?)?$"))

    test(m"a config file is located in an ancestor directory"):
      read(project(t"tel 1.0\n\nclasspath out/tests.jar\n"), t"classpath")

    . assert(_ == t"out/tests.jar")

    test(m"an absent keyword reads as Unset"):
      read(project(t"tel 1.0\n\nclasspath out/tests.jar\n"), t"failFast")

    . assert(_ == Unset)

    test(m"a directory with no config reads as Unset"):
      read(scratch(), t"classpath")

    . assert(_ == Unset)

    test(m"repeated classpath entries join with ':'"):
      read(project(t"tel 1.0\n\nclasspath out/a.jar\nclasspath out/b.jar\n"), t"classpath")

    . assert(_ == t"out/a.jar:out/b.jar")

    test(m"a bare keyword reads as true"):
      read(project(t"tel 1.0\n\nfail-fast\n"), t"failFast")

    . assert(_ == t"true")

    test(m"a timeout is read from the config and parsed as a duration"):
      read(project(t"tel 1.0\n\ntimeout 10m\n"), t"timeout").let(Budget.parse(_))

    . assert(_ == 600_000_000_000L)

    test(m"a timed-out run is recorded as timed-out"):
      Journal.Outcome.TimedOut.show

    . assert(_ == RunRecord.timedOut)

    test(m"suites are discovered from a directory-form classpath entry"):
      val root = scratch()
      val services = root / "META-INF" / "services"
      services.create[Directory](CreateFlag.Parents)

      (services / "probably.Suite")
      . write(t"# source: one.scala\nexample.Tests\n\n# source: two.scala\nother.Tests\n")

      Suites.discover(LocalClasspath(List(Classpath.Entry.Directory(root.encode))*))

    . assert(_ == List(t"example.Tests", t"other.Tests"))

    test(m"glob classpath entries expand, sorted, one segment at a time"):
      val root = scratch()
      (root / "b" / "test").create[Directory](CreateFlag.Parents)
      (root / "a" / "test").create[Directory](CreateFlag.Parents)
      (root / "a" / "other").create[Directory](CreateFlag.Parents)
      (root / "b" / "test" / "out.jar").write(t"x")
      (root / "a" / "test" / "out.jar").write(t"x")
      val base = root.encode

      Suites.expand(base, t"$base/*/test/out.jar").map(_.skip(base.length))

    . assert(_ == List(t"/a/test/out.jar", t"/b/test/out.jar"))

    test(m"glob classpath entries support ? and character ranges"):
      val root = scratch()
      (root / "m1.jar").write(t"x")
      (root / "m2.jar").write(t"x")
      (root / "n1.jar").write(t"x")
      val base = root.encode

      Suites.expand(base, t"$base/m?.jar").map(_.skip(base.length)) +
        Suites.expand(base, t"$base/[n]1.jar").map(_.skip(base.length))

    . assert(_ == List(t"/m1.jar", t"/m2.jar", t"/n1.jar"))

    test(m"a whole-segment ** spans directories"):
      val root = scratch()
      (root / "x" / "deep" / "test").create[Directory](CreateFlag.Parents)
      (root / "y").create[Directory](CreateFlag.Parents)
      (root / "x" / "deep" / "test" / "out.jar").write(t"x")
      (root / "y" / "out.jar").write(t"x")
      val base = root.encode

      Suites.expand(base, t"$base/**/out.jar").map(_.skip(base.length))

    . assert(_ == List(t"/x/deep/test/out.jar", t"/y/out.jar"))

    test(m"an edited config file is reparsed"):
      val directory = project(t"tel 1.0\n\nclasspath out/old.jar\n")
      val first = read(directory, t"classpath")
      // The project root is two levels above `sub/dir`, where the config was read from.
      val file: Optional[Path on Linux] =
        directory.parent.let(_.parent).let(_ / ".pyrocosm" / "fume" / "config.tel")

      file.let(_.write(t"tel 1.0\n\nclasspath out/renewed.jar\n"))
      (first, read(directory, t"classpath"))

    . assert(_ == (t"out/old.jar", t"out/renewed.jar"))

    // The journal persists every run under the runs directory, located from the environment:
    // these tests give it a scratch state home of their own.
    val stateHome: Path on Linux = scratch()
    given Environment = name => if name == t"XDG_STATE_HOME" then stateHome.encode else Unset

    def start(scheduled: List[Text], selection: List[Text] = Nil): Text =
      Journal.start
        ( t"/work/project", t"1", RunRecord.human, List(t"out.jar"), selection, scheduled, t"here" )
        ( () => () )

    test(m"a started run is entered in the active ledger"):
      val id = start(List(t"a.Tests"), List(t"kind:bench"))
      Journal.active.seek(_.id == id).let: run => (run.running, run.record.scheduled)

    . assert(_ == (true, List(t"a.Tests")))

    test(m"a finished run moves to the completed ledger"):
      val id = start(List(t"b.Tests"))
      Journal.finish(id, Journal.Outcome.Passed, Unset)

      ( Journal.active.exists(_.id == id),
        Journal.completed.seek(_.id == id).let(_.record.outcome) )

    . assert(_ == (false, t"passed"))

    // A run is a job of the daemon's registry from its start to its end, under its own id.
    test(m"a run in flight is a running job, named as the run is and asked for by its invoker"):
      val id = start(List(t"j.Tests"))
      val name: Text = Journal.name(id).or(t"")

      val job: Optional[(Boolean, Boolean, Text)] =
        pyrocosm.Jobs.shared(id).let: job =>
          (job.running, Inline.plain(job.title) == t"$name · project", job.invoker)

      Journal.finish(id, Journal.Outcome.Passed, Unset)
      (name != t"", job)

    . assert(_ == (true, (true, true, t"human")))

    test(m"a finished run's job has ended as the run did"):
      def ended(outcome: Journal.Outcome): Optional[Text] =
        val id = start(List(t"k.Tests"))
        Journal.finish(id, outcome, Unset)
        pyrocosm.Jobs.shared(id).let(_.outcome).let(_.word)

      List
        ( ended(Journal.Outcome.Passed), ended(Journal.Outcome.Failed),
          ended(Journal.Outcome.Aborted), ended(Journal.Outcome.TimedOut) )

    . assert(_ == List(t"succeeded", t"failed", t"cancelled", t"timed-out"))

    test(m"a run in flight is called off by its job, and a finished one is not"):
      val called: Atomic[Int] = Atomic(0)

      val id: Text =
        Journal.start
          ( t"/work/project", t"1", RunRecord.human, List(t"out.jar"), Nil, List(t"l.Tests"),
            t"here" )
          ( () => called() = called() + 1 )

      val during: Boolean = Journal.cancel(id)
      Journal.finish(id, Journal.Outcome.Aborted, Unset)
      (during, Journal.cancel(id), called())

    . assert(_ == (true, false, 1))

    test(m"a run's progress is its job's, with the caption and the verdict as its state"):
      val id = start(List(t"m.Tests"))

      val activity: pyrocosm.Activity =
        pyrocosm.Activity
          ( t"progress", Inline.text(t"3/4"), pyrocosm.Status.Fraction(0.75),
            state = List(Inline.Textual(t"green so far")) )

      Journal.progress(id, activity)

      val job: Optional[(pyrocosm.Status, Text)] =
        pyrocosm.Jobs.shared(id).let: job => (job.status, Inline.plain(job.state))

      Journal.finish(id, Journal.Outcome.Passed, Unset)
      job

    . assert(_ == (pyrocosm.Status.Fraction(0.75), t"3/4 · green so far"))

    test(m"a run given a reserved id is entered under it"):
      val reserved: Text = Runs.id(now())

      val id: Text =
        Journal.start
          ( t"/work/project", t"1", RunRecord.human, List(t"out.jar"), Nil, List(t"n.Tests"),
            t"here", reserved = reserved )
          ( () => () )

      Journal.finish(id, Journal.Outcome.Passed, Unset)
      (id == reserved, Runs.read(reserved).let(_.id) == reserved)

    . assert(_ == (true, true))

    // The gauge of a board whose run is a job has the job's id, so the run is shown once.
    test(m"a display's gauge has its board's job's id, and `progress` where it has none"):
      def gauge(board: Optional[pyrocosm.Board]): Optional[Text] =
        val display = fume.Display(Model(), t"A", Unset, board)
        display.refresh(force = true)
        display.activity.let(_.id)

      (gauge(pyrocosm.Board(t"A", job = t"run-1")), gauge(Unset))

    . assert(_ == (t"run-1", t"progress"))

    test(m"each suite's verdict is recorded against its run"):
      val id = start(List(t"c.Tests", t"d.Tests"))
      Journal.record(id, t"c.Tests", true, Unset, at(0L), Unset, false)
      Journal.record(id, t"d.Tests", false, Unset, at(0L), Unset, false)
      Journal.finish(id, Journal.Outcome.Failed, Unset)

      Journal.completed.seek(_.id == id).let: run =>
        (run.record.suites.map(_.suite), run.record.failures)

    . assert(_ == (List(t"c.Tests", t"d.Tests"), 1))

    test(m"a run in flight names the suite it is running"):
      val id = start(List(t"e.Tests"))
      Journal.began(id, t"e.Tests")
      val during = Journal.active.seek(_.id == id).let(_.current)
      Journal.record(id, t"e.Tests", true, Unset, at(0L), Unset, false)
      (during, Journal.active.seek(_.id == id).let(_.current))

    . assert(_ == (t"e.Tests", Unset))

    test(m"a run in flight is listed once, however the history is loaded around it"):
      val id = start(List(t"g.Tests"))
      val during: Int = Journal.completed.count(_.id == id) + Journal.all(100).count(_.id == id)
      Journal.finish(id, Journal.Outcome.Passed, Unset)
      val after: Int = Journal.completed.count(_.id == id) + Journal.all(100).count(_.id == id)
      (during, after, Journal.completed.seek(_.id == id).let(_.record.outcome))

    . assert(_ == (1, 2, t"passed"))

    test(m"a run's record is persisted in the runs directory, and read back"):
      val id = start(List(t"f.Tests"))
      Journal.finish(id, Journal.Outcome.Passed, Unset)

      Runs.read(id).let: record =>
        (record.id == id, record.workspace, record.outcome, record.scheduled)

    . assert(_ == (true, t"/work/project", t"passed", List(t"f.Tests")))

    test(m"a run is titled by its directory, whichever suite it is running or ran last"):
      val id = start(List(t"h.Tests", t"i.Tests"))
      val before = Journal.active.seek(_.id == id).let(_.record.title)
      Journal.began(id, t"h.Tests")
      val during = Journal.active.seek(_.id == id).let(_.record.title)
      Journal.record(id, t"h.Tests", true, Unset, at(0L), Unset, false)
      Journal.record(id, t"i.Tests", true, Unset, at(0L), Unset, false)
      Journal.finish(id, Journal.Outcome.Passed, Unset)
      (before, during, Journal.completed.seek(_.id == id).let(_.record.title))

    . assert(_ == (t"project", t"project", t"project"))

    test(m"a run with no directory is named by its fallback"):
      ( RunRecord.name(t"", t"run 1"), RunRecord.name(t"/", t"run 1"),
        RunRecord.name(t"/work/soundness/", t"run 1") )

    . assert(_ == (t"run 1", t"run 1", t"soundness"))

    test(m"run ids sort by time and are well-formed"):
      val id: Text = Runs.id(at(1_700_000_000_000L))
      (id.keep(15), id.length)

    . assert(_ == (t"20231114-221320", 20))

    test(m"a run under Codex is detected from CODEX_SANDBOX"):
      given Environment = name => if name == t"CODEX_SANDBOX" then t"1" else Unset
      Invokers.detect

    . assert(_ == RunRecord.codex)

    test(m"a run under Claude Code is detected from CLAUDECODE"):
      given Environment = name => if name == t"CLAUDECODE" then t"1" else Unset
      Invokers.detect

    . assert(_ == RunRecord.claude)

    test(m"a run is a human's unless a variable is set to 1"):
      given Environment = name => if name == t"CLAUDECODE" then t"0" else Unset
      Invokers.detect

    . assert(_ == RunRecord.human)

    // Who ran the command is Pyrocosm's to say, so a workflow's run is recorded as one.
    test(m"a run in a GitHub Actions workflow is detected from GITHUB_ACTIONS"):
      given Environment = name => if name == t"GITHUB_ACTIONS" then t"true" else Unset
      Invokers.detect

    . assert(_ == RunRecord.githubActions)

    test(m"a word no fume wrote for who launched a run is read as a human's"):
      (Invokers.of(t"robot"), Invokers.of(t"mcp"))

    . assert(_ == (RunRecord.human, RunRecord.mcp))

    // The build puts `res/` on the client's classpath, so each agent's icon is a resource,
    // and is given to a page as the SVG which draws it.
    test(m"Claude's icon is drawn from the classpath"):
      import Invokers.drawing
      pyrocosm.Invoker.Claude.drawing.let(_.starts(t"<svg"))

    . assert(_ == true)

    test(m"the MCP logo is drawn from the classpath, for runs launched through the server"):
      (Invokers.drawing(t"mcp").let(_.starts(t"<svg")), Invokers.icon(t"mcp"))

    . assert(_ == (true, t"mcp"))

    test(m"Codex's icon is drawn from the classpath"):
      import Invokers.drawing
      pyrocosm.Invoker.Codex.drawing.let(_.starts(t"<svg"))

    . assert(_ == true)

    test(m"a human, a workflow and another fume have no icon to draw"):
      import Invokers.drawing

      ( pyrocosm.Invoker.Human.drawing,
        pyrocosm.Invoker.GithubActions.drawing,
        Invokers.drawing(RunRecord.remote) )

    . assert(_ == (Unset, Unset, Unset))

    test(m"the load gate's gauge is empty where the wait begins and full at the target"):
      List(Load.nearness(8.0, 8.0, 1.0), Load.nearness(8.0, 1.0, 1.0), Load.nearness(8.0, 0.5, 1.0))

    . assert(_ == List(0.0, 1.0, 1.0))

    test(m"the load gate's gauge is logarithmic, each halving of the load an equal step"):
      List(4.0, 2.0).map: load => (Load.nearness(8.0, load, 1.0)*300.0 + 0.5).toInt

    . assert(_ == List(100, 200))

    test(m"a load which rises past where the wait began empties the gauge, and no further"):
      Load.nearness(4.0, 16.0, 1.0)

    . assert(_ == 0.0)

    test(m"the wait for the load is an activity captioned with the load and the target"):
      val activity: pyrocosm.Activity = Load.waiting(4.0, 2.0, 1.0)

      val half: Boolean = activity.status match
        case pyrocosm.Status.Fraction(value) => (value*100.0 + 0.5).toInt == 50
        case _                               => false

      (Inline.plain(activity.title), half)

    . assert(_ == (t"load average 2.00; waiting for it to fall below 1.00", true))

    test(m"a load average renders to two decimal places"):
      List(Load.show(0.5), Load.show(12.0), Load.show(1.05))

    . assert(_ == List(t"0.50", t"12.00", t"1.05"))

    test(m"a bare target number is seconds"):
      Budget.parse(t"90")

    . assert(_ == 90_000_000_000L)

    test(m"target suffixes select seconds, minutes and hours"):
      List(Budget.parse(t"45s"), Budget.parse(t"10m"), Budget.parse(t"2h"), Budget.parse(t"1.5m"))

    . assert(_ == List(45_000_000_000L, 600_000_000_000L, 7_200_000_000_000L, 90_000_000_000L))

    test(m"a target must be a positive duration"):
      List(Budget.parse(t"0"), Budget.parse(t"-5"), Budget.parse(t"soon"), Budget.parse(t""))

    . assert(_ == List(Unset, Unset, Unset, Unset))

    test(m"the derived factor is the budget over the expectation"):
      List(Budget.factor(60_000_000_000L, 120_000_000_000L),
           Budget.factor(600_000_000_000L, 150_000_000_000L))

    . assert(_ == List(t"0.500000000", t"4.000000000"))

    test(m"a colossal expectation cannot round the factor to zero"):
      Budget.factor(1L, 100_000_000_000L)

    . assert(_ == t"0.000000001")

    test(m"budgets render as every Pyrocosm tool renders a length of time"):
      List(Budget.show(12_300_000_000L), Budget.show(246_000_000_000L), Budget.show(420_000_000L))

    . assert(_ == List(t"12s", t"4m 6s", t"420ms"))

    test(m"flags lower to wire terms: kinds, tags, axes, exclusions, then terms"):
      Selection.lower
        ( List(t"bench,stress", t"test"),
          List(t"slow,network", t"nightly"),
          List(t"N=4,8"),
          List(t"tag:flaky"),
          List(t"parseJson") )

    . assert:
        _ == List(t"kind:bench", t"kind:stress", t"kind:test", t"tag:slow,network", t"tag:nightly",
                  t"N=4,8", t"not:tag:flaky", t"parseJson")

    val lowered: List[Text] =
      List(t"kind:bench", t"tag:slow", t"N=4", t"not:tag:flaky", t"parseJson", t"jacinta/**")

    test(m"raw words lower the same way, with the terms they are given"):
      Selection.words
        ( List(t"--bench", t"-t", t"slow", t"--axis=N=4", t"-x", t"tag:flaky", t"-c", t"out.jar",
               t"--suite", t"x.Tests", t"parseJson", t"--fail-fast", t"--target=90", t"jacinta/**"),
          List(t"parseJson", t"jacinta/**") )

    . assert(_ == lowered)

    test(m"a bare word offers the monikers of a schedule read from no index, and nothing else"):
      cores(Suggest.terms(t"", schedule.map(Index.unindexed)))

    . assert(_ == List(t"parseJson", t"sweep", t"ratio"))

    test(m"a typed word offers the suite ids and hex ids of such a schedule too"):
      ( cores(Suggest.terms(t"jac", schedule.map(Index.unindexed))),
        cores(Suggest.terms(t"d4", schedule.map(Index.unindexed))) )

    . assert(_ == (List(t"jacinta"), List(t"d4e5f6")))

    test(m"once a test is identified, its axes are offered as incomplete stubs"):
      Suggest.axes(t"", List(t"parseJson"), schedule).map: suggestion =>
        (suggestion.core, suggestion.incomplete)

    . assert(_ == List((t"N=", true), (t"parser=", true)))

    test(m"an integral axis offers its values and range templates"):
      texts(Suggest.axes(t"N=", List(t"parseJson"), schedule))

    . assert(_ == List(t"N=4", t"N=8", t"N=64", t"N=4..64", t"N=4..", t"N=..64"))

    test(m"after a comma the remaining values follow behind the typed prefix"):
      Suggest.axes(t"N=4,", List(t"parseJson"), schedule).map: s => (s.prefix, s.core)

    . assert(_ == List((t"N=4,", t"8"), (t"N=4,", t"64")))

    test(m"an axis word offers nothing when no test is identified"):
      Suggest.axes(t"N=", List(t"kind:bench", t"tag:slow"), schedule)

    . assert(_ == Nil)

    test(m"a discrete axis offers its labels and no templates"):
      texts(Suggest.axes(t"parser=", List(t"a1b2c3"), schedule))

    . assert(_ == List(t"parser=jacinta", t"parser=circe"))

    test(m"an emergent axis offers range templates from its declared bounds"):
      texts(Suggest.axes(t"N=", List(t"sweep"), schedule))

    . assert(_ == List(t"N=2..16", t"N=2..", t"N=..16"))

    test(m"a decimal axis renders its extremes as written"):
      texts(Suggest.axes(t"x=", List(t"ratio"), schedule))

    . assert(_ == List(t"x=0.5", t"x=1.5", t"x=0.5..1.5", t"x=0.5..", t"x=..1.5"))

    test(m"a glob identifies tests, and kind: and tag: terms narrow them"):
      ( texts(Suggest.axes(t"N=", List(t"jacinta/**"), schedule)),
        texts(Suggest.axes(t"N=", List(t"**", t"kind:stress"), schedule)),
        texts(Suggest.axes(t"N=", List(t"**", t"tag:heavy"), schedule)) )

    . assert:
        _ == ( List(t"N=4", t"N=8", t"N=64", t"N=4..64", t"N=4..", t"N=..64"),
               List(t"N=2..16", t"N=2..", t"N=..16"),
               List(t"N=2..16", t"N=2..", t"N=..16") )

    test(m"values from several identified tests union, and templates span them"):
      texts(Suggest.axes(t"N=", List(t"parseJson", t"sweep"), schedule))

    . assert(_ == List(t"N=4", t"N=8", t"N=64", t"N=2..64", t"N=2..", t"N=..64"))

    test(m"the --axis operand offers stubs until an = is typed"):
      ( cores(Suggest.axes(t"", List(t"parseJson"), schedule)),
        texts(Suggest.axes(t"parser=", List(t"parseJson"), schedule)) )

    . assert(_ == (List(t"N=", t"parser="), List(t"parser=jacinta", t"parser=circe")))

    test(m"tag and kind operands continue after a comma"):
      ( Suggest.tags(t"slow,", schedule).map { s => (s.prefix, s.core) },
        Suggest.kinds(t"bench,").map(_.core) )

    . assert(_ == (List((t"slow,", t"heavy")), List(t"test", t"stress", t"profile")))

    test(m"axes render for listing as values or bounds"):
      schedule.map: test => Suggest.axesText(test.axes)

    . assert(_ == List(t"N=4,8,64;parser=jacinta,circe", t"-", t"N=2..16", t"x=0.5,1.5"))

    test(m"a listing pre-pass announcing every suite before any test still nests by declaration"):
      val model = Model()
      model.handle(TestEvent.SuiteStarted(root, 0L))
      model.handle(TestEvent.SuiteStarted(suiteA, 0L))
      model.handle(TestEvent.SuiteStarted(suiteB, 0L))
      model.handle(TestEvent.TestScheduled(testX, t"check", Unset, Nil, Nil))
      model.handle(TestEvent.TestScheduled(testA1, t"check", Unset, Nil, Nil))
      model.handle(TestEvent.TestScheduled(testB1, t"check", Unset, Nil, Nil))
      paths(model.state())

    . assert(_ == List(t"root", t"root/x", t"root/A", t"root/A/a1", t"root/B", t"root/B/b1"))

    test(m"a queued runner's per-test announcements seed rows without claiming a schedule"):
      val model = Model()
      model.handle(TestEvent.SuiteStarted(root, 0L))
      model.handle(TestEvent.TestScheduled(testX, t"check", Unset, Nil, Nil))
      val announced = model.state()
      model.listed()
      (announced.scheduled, paths(announced), model.state().scheduled)

    . assert(_ == (false, List(t"root", t"root/x"), true))

    test(m"the live table keeps the row of a line nothing has happened to"):
      val model = Model()
      val memo = Blocks.RowMemo()
      model.handle(TestEvent.SuiteStarted(root, 0L))
      model.handle(TestEvent.TestScheduled(testX, t"check", Unset, Nil, Nil))
      model.handle(TestEvent.TestScheduled(testA1, t"check", Unset, Nil, Nil))

      def rows(): List[Block.Row] =
        memo.begin()
        model.state().lines.map(memo.row(_, false)(Block.Row(Nil)))

      // A row has no equality, so whether one was kept is whether it is the same object.
      def kept(left: Block.Row, right: Block.Row): Boolean = (left, right) match
        case (left: AnyRef, right: AnyRef) => left eq right

      val before = rows()
      model.handle(TestEvent.TestCompleted(testX, t"check", Nil, passed, Nil, 0L))
      val after = rows()
      (paths(model.state()), before.zip(after).map(kept(_, _)))

    . assert:
        _ == (List(t"root", t"root/x", t"root/A", t"root/A/a1"), List(true, false, true, true))

    test(m"a plain run's lines keep their arrival order"):
      val model = Model()
      model.handle(TestEvent.SuiteStarted(root, 0L))
      model.handle(TestEvent.TestCompleted(testX, t"check", Nil, passed, Nil, 0L))
      model.handle(TestEvent.SuiteStarted(suiteA, 0L))
      model.handle(TestEvent.TestCompleted(testA1, t"check", Nil, passed, Nil, 0L))
      model.handle(TestEvent.SuiteEnded(suiteA, 0L))
      model.handle(TestEvent.SuiteStarted(suiteB, 0L))
      model.handle(TestEvent.TestCompleted(testB1, t"check", Nil, passed, Nil, 0L))
      model.handle(TestEvent.SuiteEnded(suiteB, 0L))
      model.handle(TestEvent.SuiteEnded(root, 0L))
      paths(model.state())

    . assert(_ == List(t"root", t"root/x", t"root/A", t"root/A/a1", t"root/B", t"root/B/b1"))

    suite(m"Charts"):
      val testA2 = ref(t"000004", Unset, List(t"root", t"A", t"a2"))

      def bench
        ( test:        TestEvent.Ref,
          mean:        Double,
          runs:        Int,
          sd:          Double,
          coordinates: List[TestEvent.Coordinate] = Nil )
      :   TestEvent.BenchmarkRecorded =

        TestEvent.BenchmarkRecorded
          ( test, coordinates, 1000000L, 1L, runs, mean, mean, mean, sd, 95, Unset, Unset, Unset,
            0L )

      def strain(test: TestEvent.Ref, concurrency: Int, operations: Long)
      :   TestEvent.StrainRecorded =

        TestEvent.StrainRecorded
          ( test, Nil, concurrency, operations, 1000000000L, 0L, 0L, 0L, 0L, 0L, Unset, Unset,
            Unset, Unset, Unset, false, 0L )

      def integral(axis: Text, value: Long): TestEvent.Coordinate =
        TestEvent.Coordinate(axis, t"integral", false, Unset, value, Unset)

      def discrete(axis: Text, value: Text): TestEvent.Coordinate =
        TestEvent.Coordinate(axis, t"discrete", false, value, Unset, Unset)

      // A cell of the crosstab of `N` against `parser`.
      def cell(n: Long, parser: Text): List[TestEvent.Coordinate] =
        List(integral(t"N", n), discrete(t"parser", parser))

      def benchModel(events: TestEvent*): Model =
        val model = Model()
        model.handle(TestEvent.SuiteStarted(root, 0L))
        model.handle(TestEvent.SuiteStarted(suiteA, 0L))
        events.each(model.handle(_))
        model

      def members(model: Model, kind: Text): List[Model.Entry] =
        Documenting.measurements(model.state()).seek(_(1) == kind).lay(Nil: List[Model.Entry])(_(2))

      val plainKey: Text = Charts.key(suiteA, t"bench", t"plain")
      val stressKey: Text = Charts.key(suiteA, t"stress", t"stress")

      val half: Double = Figures.tQuantile(95, 9)*100000.0/10.0.sqrt

      val expectedBars: List[Charts.Bar] =
        List
          ( Charts.Bar(t"a1", 2.0, (2000000.0 - half)/1e6, (2000000.0 + half)/1e6),
            Charts.Bar(t"a2", 0.5, 0.5, 0.5) )

      val expectedPlain: Charts.BarData =
        Charts.BarData(List(Charts.Slice(t"mean", expectedBars)), Charts.Timebase(t"ms", 1e6))

      // A bar whose confidence interval is empty: a single run, or none yet.
      def flat(label: Text, mean: Double): Charts.Bar = Charts.Bar(label, mean, mean, mean)

      // The block kinds of a board, groups flattened, for checking where a figure stands.
      def kinds(blocks: List[Block]): List[Text] =
        blocks.bind[List[Text], Text, List[Text]]:
          case Block.Group(content)   => kinds(content)
          case Block.Figure(_)        => List(t"figure")
          case Block.Table(_, _, _)   => List(t"table")
          case Block.Heading(_, _, _) => List(t"heading")
          case Block.Chart(_, _)      => List(t"chart")
          case _                      => List(t"other")

      test(m"the timebase follows the report's thresholds"):
        ( Charts.timebase(50000.0).label,
          Charts.timebase(2000000.0).label,
          Charts.timebase(500000000.0).label )

      . assert(_ == (t"µs", t"ms", t"s"))

      test(m"a group's plain benchmarks are one series of mean-and-interval bars in its timebase"):
        val model =
          benchModel(bench(testA1, 2000000.0, 10, 100000.0), bench(testA2, 500000.0, 1, 0.0))

        Charts.plain(members(model, t"bench"))

      . assert(_ == expectedPlain)

      test(m"a scheduled benchmark holds an empty bar until it records"):
        val model =
          benchModel
            ( TestEvent.TestScheduled(testA1, t"bench", Unset, Nil, Nil),
              TestEvent.TestScheduled(testA2, t"bench", Unset, Nil, Nil),
              bench(testA2, 40000.0, 1, 0.0) )

        Charts.plain(members(model, t"bench")).slices.bind(_.bars)

      . assert(_ == List(flat(t"a1", 0.0), flat(t"a2", 40.0)))

      test(m"a benchmark over one axis has a bar per value"):
        val model =
          benchModel
            ( bench(testA1, 40000.0, 1, 0.0, List(integral(t"N", 8))),
              bench(testA1, 60000.0, 1, 0.0, List(integral(t"N", 64))) )

        members(model, t"bench").head.let(Charts.axial(_))

      . assert:
          _ ==
            Charts.BarData
              ( List(Charts.Slice(t"a1", List(flat(t"8", 40.0), flat(t"64", 60.0)))),
                Charts.Timebase(t"µs", 1e3) )

      test(m"a two-axis benchmark has a group per first-axis value, a bar per second-axis value"):
        val model =
          benchModel
            ( bench(testA1, 10000.0, 1, 0.0, cell(4, t"jacinta")),
              bench(testA1, 20000.0, 1, 0.0, cell(4, t"circe")),
              bench(testA1, 30000.0, 1, 0.0, cell(8, t"jacinta")),
              bench(testA1, 40000.0, 1, 0.0, cell(8, t"circe")) )

        members(model, t"bench").head.let(Charts.axial(_)).let(_.slices)

      . assert:
          _ ==
            List
              ( Charts.Slice(t"jacinta", List(flat(t"4", 10.0), flat(t"8", 30.0))),
                Charts.Slice(t"circe", List(flat(t"4", 20.0), flat(t"8", 40.0))) )

      val scheduledGrid: TestEvent.TestScheduled =
        TestEvent.TestScheduled
          ( testA1,
            t"bench",
            Unset,
            Nil,
            List
              ( axis(t"N", t"integral", List(t"4", t"8")),
                axis(t"parser", t"discrete", List(t"jacinta", t"circe")) ) )

      test(m"a scheduled crosstab is prefilled with empty bars, in the schedule's order"):
        val model = benchModel(scheduledGrid)
        members(model, t"bench").head.let(Charts.axial(_)).let(_.slices)

      . assert:
          _ ==
            List
              ( Charts.Slice(t"jacinta", List(flat(t"4", 0.0), flat(t"8", 0.0))),
                Charts.Slice(t"circe", List(flat(t"4", 0.0), flat(t"8", 0.0))) )

      test(m"a record into a prefilled crosstab raises its own bar and revises only that series"):
        val charts = Charts()
        val model = benchModel(scheduledGrid, bench(testA1, 200.0, 1, 0.0, cell(4, t"jacinta")))
        val key = Charts.key(suiteA, t"bench", testA1.id)
        val figure: Optional[pyrocosm.Figure] = charts.refresh(model.state())(key)

        model.handle(bench(testA1, 100.0, 1, 0.0, cell(8, t"circe")))
        charts.refresh(model.state())

        val part: Text = figure.let(_.revision()) match
          case pyrocosm.Figure.Revision.Replace(part, _) => part
          case _                                         => t"none"

        val data = members(model, t"bench").head.let(Charts.axial(_))
        (part, data.let(_.slices.map(_.bars.map(_.mean))))

      . assert(_ == (t"series-1", List(List(0.2, 0.0), List(0.0, 0.1))))

      test(m"a scheduled axial benchmark's table lists its values blank until they record"):
        val model =
          benchModel
            ( TestEvent.TestScheduled
                ( testA1, t"bench", Unset, Nil, List(axis(t"N", t"integral", List(t"4", t"8"))) ),
              TestEvent.TestStarted(testA1, 0L) )

        val document = Documenting.document(model.state())

        document.groups.bind(_.blocks).sweep:
          case Doc.Block.Table(title, _, rows, _, _) =>
            (title.let(_.id), rows.size, rows.map(_.head.or(Doc.Datum.Blank)))

      . assert(_ == List((testA1.id, 2, List(Doc.Datum.Str(t"4"), Doc.Datum.Str(t"8")))))

      test(m"a recorded bar replaces only the bars when it fits the axes"):
        val charts = Charts()

        val model =
          benchModel
            ( TestEvent.TestScheduled(testA1, t"bench", Unset, Nil, Nil),
              TestEvent.TestScheduled(testA2, t"bench", Unset, Nil, Nil),
              bench(testA2, 40000.0, 1, 0.0) )

        val figure: Optional[pyrocosm.Figure] = charts.refresh(model.state())(plainKey)
        model.handle(bench(testA1, 20000.0, 1, 0.0))
        charts.refresh(model.state())

        figure.let(_.revision()) match
          case pyrocosm.Figure.Revision.Replace(part, _) => part
          case _                                         => t"none"

      . assert(_ == t"series-0")

      test(m"a stress curve is throughput against concurrency, each step once"):
        val model =
          benchModel
            ( strain(testA1, 1, 100L),
              strain(testA1, 2, 180L),
              strain(testA1, 2, 999L),
              strain(testA1, 4, 300L) )

        Charts.curves(members(model, t"stress"))

      . assert(_ == List(Charts.Curve(t"a1", List((1, 100.0), (2, 180.0), (4, 300.0)))))

      test(m"a refresh with nothing new keeps the figure and revises nothing"):
        val charts = Charts()
        val model = benchModel(strain(testA1, 1, 100L), strain(testA1, 2, 180L))
        val first: Optional[pyrocosm.Figure] = charts.refresh(model.state())(stressKey)
        val second: Optional[pyrocosm.Figure] = charts.refresh(model.state())(stressKey)
        (first.present, first.let(_.id) == second.let(_.id), first.let(_.revision()).absent)

      . assert(_ == (true, true, true))

      test(m"a new point revises the same figure in place"):
        val charts = Charts()
        val model = benchModel(strain(testA1, 1, 100L), strain(testA1, 2, 180L))
        val first: Optional[pyrocosm.Figure] = charts.refresh(model.state())(stressKey)
        model.handle(strain(testA1, 4, 300L))
        val second: Optional[pyrocosm.Figure] = charts.refresh(model.state())(stressKey)

        ( first.let(_.id) == second.let(_.id),
          second.let(_.revision()).present,
          second.let(_.svg.contains(t"series-0")).or(false) )

      . assert(_ == (true, true, true))

      test(m"a group appearing adds its figure"):
        val charts = Charts()
        val model = benchModel(strain(testA1, 1, 100L), strain(testA1, 2, 180L))
        val first = charts.refresh(model.state()).to[List].size
        model.handle(bench(testA2, 2000000.0, 10, 100000.0))
        val second = charts.refresh(model.state()).to[List].size
        (first, second)

      . assert(_ == (1, 2))

      test(m"the web board places each chart above its table, and the terminal board has none"):
        val charts = Charts()

        val model =
          benchModel
            ( bench(testA2, 2000000.0, 10, 100000.0),
              strain(testA1, 1, 100L),
              strain(testA1, 2, 180L) )

        val state = model.state()
        val document = Documenting.document(state)

        ( kinds(Blocks.board(state, document, charts.refresh(state)).to[List]),
          kinds(Blocks.board(state, document).to[List]) )

      . assert:
          _ ==
            ( List(t"heading", t"figure", t"table", t"heading", t"figure", t"table"),
              List(t"heading", t"table", t"heading", t"other", t"chart", t"table") )

      // The four cells of `N` against `parser`, recorded.
      def gridModel(): Model =
        benchModel
          ( bench(testA1, 10000.0, 1, 0.0, cell(4, t"jacinta")),
            bench(testA1, 20000.0, 1, 0.0, cell(4, t"circe")),
            bench(testA1, 30000.0, 1, 0.0, cell(8, t"jacinta")),
            bench(testA1, 40000.0, 1, 0.0, cell(8, t"circe")) )

      def once(test: TestEvent.Ref): Rotations = Rotations.none.turned(test.id)

      // A benchmark's grid: its axes as laid out, its column titles, and its rows' leading cells.
      def grids(model: Model, rotations: Rotations): List[(List[Text], List[Text], List[Text])] =
        Documenting.document(model.state(), rotations).groups.bind(_.blocks).sweep:
          case Doc.Block.Table(_, columns, rows, _, axes) if !axes.nil =>
            val leads: List[Text] = rows.map(_.head.or(Doc.Datum.Blank)).sweep:
              case Doc.Datum.Str(text) => text

            (axes, columns.map(_.title), leads)

      test(m"a turn moves the first axis to the end, and as many turns as axes come round"):
        val axes = List(t"N", t"parser", t"document")

        ( Rotations.turn(axes, 1),
          Rotations.turn(axes, 2),
          Rotations.turn(axes, 3),
          Rotations.turn(List(t"N", t"parser"), 1),
          Rotations.turn(List(t"N"), 1) )

      . assert:
          _ ==
            ( List(t"parser", t"document", t"N"),
              List(t"document", t"N", t"parser"),
              List(t"N", t"parser", t"document"),
              List(t"parser", t"N"),
              List(t"N") )

      test(m"a two-axis benchmark turned once has a group per second-axis value"):
        members(gridModel(), t"bench").head.let(Charts.axial(_, once(testA1))).let(_.slices)

      . assert:
          _ ==
            List
              ( Charts.Slice(t"4", List(flat(t"jacinta", 10.0), flat(t"circe", 20.0))),
                Charts.Slice(t"8", List(flat(t"jacinta", 30.0), flat(t"circe", 40.0))) )

      test(m"a two-axis benchmark turned twice is as it was declared"):
        val twice = once(testA1).turned(testA1.id)
        val entry = members(gridModel(), t"bench").head
        entry.let(Charts.axial(_, twice)) == entry.let(Charts.axial(_))

      . assert(_ == true)

      test(m"a turn of one test leaves another as it was declared"):
        val entry = members(gridModel(), t"bench").head
        entry.let(Charts.axial(_, once(testA2))) == entry.let(Charts.axial(_))

      . assert(_ == true)

      test(m"a two-axis benchmark's grid is turned with its chart"):
        val model = gridModel()
        (grids(model, Rotations.none), grids(model, once(testA1)))

      . assert:
          _ ==
            ( List((List(t"N", t"parser"), List(t"N", t"jacinta", t"circe"), List(t"4", t"8"))),
              List
                ( ( List(t"parser", t"N"),
                    List(t"parser", t"4", t"8"),
                    List(t"jacinta", t"circe") ) ) )

      // A cell of `N` against `parser` against `document`.
      def cube(n: Long, parser: Text, document: Text): List[TestEvent.Coordinate] =
        cell(n, parser) + List(discrete(t"document", document))

      def cubeModel(): Model =
        benchModel
          ( bench(testA1, 10000.0, 1, 0.0, cube(4, t"jacinta", t"small")),
            bench(testA1, 20000.0, 1, 0.0, cube(4, t"circe", t"small")),
            bench(testA1, 30000.0, 1, 0.0, cube(8, t"jacinta", t"small")),
            bench(testA1, 40000.0, 1, 0.0, cube(8, t"circe", t"large")) )

      test(m"a three-axis benchmark has a group per pair of values, a bar per third-axis value"):
        members(cubeModel(), t"bench").head.let(Charts.axial(_)).let(_.slices)

      . assert:
          _ ==
            List
              ( Charts.Slice
                  ( t"small",
                    List
                      ( flat(t"4, jacinta", 10.0), flat(t"4, circe", 20.0),
                        flat(t"8, jacinta", 30.0), flat(t"8, circe", 0.0) ) ),
                Charts.Slice
                  ( t"large",
                    List
                      ( flat(t"4, jacinta", 0.0), flat(t"4, circe", 0.0),
                        flat(t"8, jacinta", 0.0), flat(t"8, circe", 40.0) ) ) )

      test(m"each turn of a three-axis benchmark gives another axis the series"):
        val entry = members(cubeModel(), t"bench").head
        val twice = once(testA1).turned(testA1.id)

        ( entry.let(Charts.axial(_, once(testA1))).let(_.slices.map(_.name)),
          entry.let(Charts.axial(_, twice)).let(_.slices.map(_.name)) )

      . assert(_ == (List(t"4", t"8"), List(t"jacinta", t"circe")))

      test(m"a three-axis benchmark's grid names each row by a column to each leading axis"):
        grids(cubeModel(), Rotations.none).map(_(1))

      . assert(_ == List(List(t"N", t"parser", t"small", t"large")))

      // The actions of the turning buttons among some blocks, in order.
      def buttons(blocks: List[Block]): List[pyrocosm.Action] = blocks.bind:
        case Block.Group(content) =>
          buttons(content)

        case Block.Paragraph(content) =>
          content.sweep:
            case Inline.Link(Inline.Destination.Internal(action), _) => action

        case _ =>
          Nil

      // A run with a benchmark over two axes, another over one, and a plain one.
      def mixedModel(): Model =
        val testA3 = ref(t"000005", Unset, List(t"root", t"A", t"a3"))
        val model = gridModel()
        model.handle(bench(testA2, 50000.0, 1, 0.0, List(integral(t"N", 8))))
        model.handle(bench(testA3, 60000.0, 1, 0.0))
        model

      test(m"only a test over several axes has a button, and only on the dashboard"):
        val state = mixedModel().state()
        val document = Documenting.document(state)
        val rotator = Rotator()
        val turnable: List[Block] = Blocks.board(state, document, rotator = rotator).to[List]
        val shown: List[pyrocosm.Action] = buttons(turnable)
        (shown == List(rotator.action(testA1.id)), buttons(Blocks.board(state, document).to[List]))

      . assert(_ == (true, Nil))

      test(m"a test's button is a link to its action, drawn as the icon of a rotation"):
        val state = gridModel().state()
        val rotator = Rotator()
        val blocks = Blocks.board(state, Documenting.document(state), rotator = rotator)
        val html: Text = pyrocosm.HtmlRenderer().blocks(blocks).show
        val anchor: Text = t"""<a href="#" id="${rotator.action(testA1.id).id}""""
        (html.contains(anchor), html.contains(t"<svg"), html.contains(t"N × parser"))

      . assert(_ == (true, true, true))

      // The titles of the first column of each grid among some blocks: the axis its rows are.
      def leading(blocks: List[Block]): List[Text] = blocks.bind:
        case Block.Group(content) =>
          leading(content)

        case Block.Table(columns, _, _) =>
          columns.head.let { column => Inline.plain(column.title) }.lay(Nil: List[Text]): title =>
            if title == t"N" || title == t"parser" then List(title) else Nil

        case _ =>
          Nil

      def reported(report: Server.Finished): List[Text] = leading(report.blocks)

      test(m"a press turns a run's test on its board while it runs, and in its report after"):
        val serving: Boolean = Server.serving
        Server.serving = true
        val run: Text = t"turning-run"
        val board = fume.Display(gridModel(), t"A")
        Server.attach(run, board)
        board.refresh(force = true)
        val declared: List[Text] = leading(board.webResults.to[List])
        val button: Optional[pyrocosm.Action] = buttons(board.webResults.to[List]).head
        val pressed: Optional[Boolean] = button.let(Server.turn(run, _))
        val live: List[Text] = leading(board.webResults.to[List])
        val terminal: List[Text] = leading(board.results.to[List])
        Server.detach(run, t"A", board, Nil)
        val kept: List[Text] = Server.done(run).bind(reported(_))
        val again: Optional[Boolean] = button.let(Server.turn(run, _))
        val back: List[Text] = Server.done(run).bind(reported(_))
        val versions: List[Int] = Server.done(run).map(_.version)
        val stranger: Boolean = Server.turn(run, pyrocosm.Action(t"other"))
        Server.forget(run)
        Server.serving = serving
        (declared, pressed, live, terminal, kept, again, back, versions, stranger)

      . assert:
          _ ==
            ( List(t"N"), true, List(t"parser"), List(t"N"), List(t"parser"), true, List(t"N"),
              List(1), false )

      test(m"a press of a test's button turns that test, and a press of anything else nothing"):
        val rotator = Rotator()
        val first = rotator.press(rotator.action(testA1.id))
        val second = rotator.press(rotator.action(testA1.id))
        val other = rotator.press(pyrocosm.Action(t"other"))
        (first, second, other, rotator.rotations.of(testA1.id), rotator.rotations.of(testA2.id))

      . assert(_ == (true, true, false, 2, 0))

      test(m"a turn redraws a chart, and the same data in the same layout sends nothing"):
        val charts = Charts()
        val state = gridModel().state()
        val key = Charts.key(suiteA, t"bench", testA1.id)
        val figure: Optional[pyrocosm.Figure] = charts.refresh(state)(key)
        val before: Optional[Text] = figure.let(_.svg)
        charts.refresh(state)
        val quiet: Boolean = figure.let(_.revision()).absent
        charts.refresh(state, once(testA1))

        val redrawn: Boolean = figure.let(_.revision()) match
          case pyrocosm.Figure.Revision.Redraw(_) => true
          case _                                  => false

        (quiet, redrawn, figure.let(_.svg) != before)

      . assert(_ == (true, true, true))

      test(m"a unit test over three axes is a grid of statuses which turns as a benchmark's does"):
        val model = Model()
        model.handle(TestEvent.SuiteStarted(root, 0L))
        model.handle(TestEvent.SuiteStarted(suiteA, 0L))

        List((4L, t"jacinta", t"small"), (8L, t"circe", t"large")).each: (n, parser, document) =>
          model.handle:
            TestEvent.TestCompleted(testA1, t"check", cube(n, parser, document), passed, Nil, 0L)

        (grids(model, Rotations.none).map(_(1)), grids(model, once(testA1)).map(_(1)))

      . assert:
          _ ==
            ( List(List(t"N", t"parser", t"small", t"large")),
              List(List(t"parser", t"document", t"4", t"8")) )

      // A failure as the board receives it: the details recorded for one failed test.
      def failed(details: TestEvent*): Doc.Document =
        Doc.Document(Nil, Doc.Totals.zero, Nil, List((testA1, details)), Nil, false)

      val dissected: TestEvent.DetailDissection =
        TestEvent.DetailDissection
          ( testA1,
            t"x*2 < 9 && x > 4",
            List
              ( TestEvent.DissectRow(0, t"x*2 < 9 && x > 4", 0, 16, t"false", t"value"),
                TestEvent.DissectRow(1, t"x*2 < 9", 0, 7, t"true", t"value"),
                TestEvent.DissectRow(1, t"x > 4", 11, 16, t"false", t"value") ),
            true )

      val contrasted: TestEvent.DetailCompare =
        TestEvent.DetailCompare
          ( testA1,
            t"Courtier(Hamlet,30)",
            t"Courtier(Hamlet,31)",
            List
              ( TestEvent.CompareRow(0, t"", t"different", t"Courtier(Hamlet,30)",
                  t"Courtier(Hamlet,31)", t""),
                TestEvent.CompareRow(1, t"age", t"different", t"30", t"31", t"") ) )

      def sizes(blocks: List[Block]): List[Int] = blocks.bind:
        case Block.Table(_, rows, _) => List(rows.size)
        case _                       => Nil

      test(m"a failure's dissection and contrast are tabulated on the board"):
        val blocks: List[Block] = Blocks.failures(failed(dissected, contrasted))
        (kinds(blocks), sizes(blocks))

      . assert(_ == (List(t"other", t"table", t"table"), List(3, 2)))

      test(m"a dissection which did not fail again carries a warning"):
        kinds(Blocks.failures(failed(dissected.copy(reproducible = false))))

      . assert(_ == List(t"other", t"table", t"other"))

      test(m"a failure with nothing to tabulate adds nothing to the board"):
        Blocks.failures(failed(TestEvent.DetailMessage(testA1, t"no"))).size

      . assert(_ == 0)

    suite(m"The printed report"):
      // A test declared at a place, which failed: its row of the results, and what it recorded.
      val placed: TestEvent.Ref = testA1.copy(file = t"src/test/a.scala", line = 12)

      def reported(details: TestEvent*): Doc.Document =
        Doc.Document
          ( List(Doc.SummaryRow(Doc.Status.Fail, placed, 1, 0L, 0L, 0L)),
            Doc.Totals(0, 1, 0, 0, List(Doc.Status.Fail)),
            Nil,
            List((placed, details)),
            Nil,
            false )

      val contrasted: TestEvent.DetailCompare =
        TestEvent.DetailCompare
          ( placed,
            t"Courtier(Hamlet,30)",
            t"Courtier(Hamlet,31)",
            List
              ( TestEvent.CompareRow(0, t"", t"different", t"Courtier(Hamlet,30)",
                  t"Courtier(Hamlet,31)", t""),
                TestEvent.CompareRow(1, t"age", t"different", t"30", t"31", t"") ) )

      val thrown: TestEvent.DetailThrows =
        TestEvent.DetailThrows
          ( placed,
            false,
            TestEvent.Trace
              ( List
                  ( TestEvent.TraceComponent
                      ( t"IllegalStateException",
                        t"no",
                        List
                          ( TestEvent.Frame(t"a.Suite", t"run", t"a.scala", 12),
                            TestEvent.Frame(t"probably.Runner", t"run", t"r.scala", 3) ) ) ) ) )

      def lines(blocks: List[Block]): List[Text] = blocks.bind:
        case diagnostic: Block.Diagnostic => List(pyrocosm.Reports.line(diagnostic))
        case _                            => Nil

      def kinds(blocks: List[Block]): List[Text] = blocks.map:
        case Block.Table(_, _, _)               => t"table"
        case Block.Heading(_, _, _)             => t"heading"
        case Block.Diagnostic(_, _, _, _, _, _) => t"diagnostic"
        case _                                  => t"other"

      def tables(blocks: List[Block]): Int = kinds(blocks).count(_ == t"table")

      def paragraphs(blocks: List[Block]): List[Text] = blocks.map:
        case Block.Paragraph(content) => Inline.plain(content)
        case _                        => t""

      def details(blocks: List[Block]): List[Int] = blocks.bind:
        case Block.Diagnostic(_, _, _, _, detail, _) => List(detail.size)
        case _                                       => Nil

      test(m"a failed test is a diagnostic at its declaration which says what was observed"):
        lines(Blocks.diagnoses(reported(contrasted)))

      . assert:
          _ ==
            List
              ( t"src/test/a.scala:12: error: a1 (000002) Expected: Courtier(Hamlet,30); " +
                t"observed: Courtier(Hamlet,31)" )

      test(m"a failed test which recorded nothing is still a diagnostic"):
        lines(Blocks.diagnoses(reported()))

      . assert(_ == List(t"src/test/a.scala:12: error: a1 (000002) Test failed"))

      test(m"a rich report sets a failure's evidence beneath its diagnostic, and nowhere else"):
        val blocks: List[Block] = Blocks.diagnoses(reported(contrasted), pyrocosm.Manner.Rich)
        (blocks.size, details(blocks))

      . assert(_ == (1, List(2)))

      test(m"a terse report follows a failure's line with its evidence, under the test's name"):
        val blocks: List[Block] = Blocks.diagnoses(reported(contrasted), pyrocosm.Manner.Terse)
        (blocks.size, details(blocks), tables(blocks))

      . assert(_ == (4, List(0), 1))

      test(m"a thrown exception's trace ends where the test framework begins"):
        Blocks.diagnoses(reported(thrown)).bind:
          case Block.Diagnostic(_, _, _, _, detail, _) =>
            detail.bind:
              case Block.Trace(stacks) => stacks.map: stack => (stack.className, stack.frames.size)
              case _                   => Nil

          case _ =>
            Nil

      . assert(_ == List((t"IllegalStateException", 1)))

      test(m"a fatal error is a diagnostic of no place, which names the tests it struck"):
        val trace: TestEvent.Trace = thrown.stack
        val struck: List[(TestEvent.Trace, List[TestEvent.Ref])] = List((trace, List(placed)))
        val document = reported().copy(results = Nil, failures = Nil, fatals = struck)
        lines(Blocks.fatals(document))

      . assert:
          _ ==
            List
              ( t"error: A fatal error occurred while a1 was running. IllegalStateException: no" )

      test(m"the report is its results, then what failed, and nothing where nothing ran"):
        val empty = Doc.Document(Nil, Doc.Totals.zero, Nil, Nil, Nil, true)

        ( kinds(Blocks.report(reported(contrasted), pyrocosm.Manner.Terse)),
          paragraphs(Blocks.report(empty)) )

      . assert:
          _ ==
            ( List(t"heading", t"table", t"diagnostic", t"other", t"other", t"table"),
              List(t"No tests matched the selection.") )

      test(m"the verdict's counts are one sentence, the same however the report is printed"):
        Blocks.verdict(Doc.Totals(210, 3, 1, 0, List(Doc.Status.Pass, Doc.Status.Fail))).bind:
          case Block.Notice(_, title, _) => List(title.lay(t"")(Inline.plain(_)))
          case Block.Paragraph(content)  => List(Inline.plain(content))
          case _                         => Nil

      . assert:
          _ ==
            List
              ( t"FAIL", t"210 passed, 3 failed, 1 aspire-passed, 0 aspire-failed, 214 total",
                t"Check Pass   Cross Fail" )

      test(m"an interrupted run whose tests had all passed is not said to have passed"):
        def word(totals: Doc.Totals, interrupted: Boolean): List[Text] =
          Blocks.verdict(totals, interrupted).bind:
            case Block.Notice(_, title, _) => List(title.lay(t"")(Inline.plain(_)))
            case _                         => Nil

        val passing: Doc.Totals = Doc.Totals(4, 0, 0, 0, List(Doc.Status.Pass))
        val failing: Doc.Totals = Doc.Totals(4, 1, 0, 0, List(Doc.Status.Pass, Doc.Status.Fail))

        word(passing, false) + word(passing, true) + word(failing, true)

      . assert(_ == List(t"PASS", t"INTERRUPTED", t"FAIL"))

      test(m"an interrupted run's verdict is a warning, and its counts are as they were"):
        Blocks.verdict(Doc.Totals(4, 0, 0, 0, List(Doc.Status.Pass)), true).bind:
          case Block.Notice(tone, _, _)  => List(tone.toString.tt)
          case Block.Paragraph(content)  => List(Inline.plain(content))
          case _                         => Nil

      . assert:
          _ ==
            List
              ( t"Warning", t"4 passed, 0 failed, 0 aspire-passed, 0 aspire-failed, 4 total",
                t"Check Pass" )

      test(m"a run of no tests has no verdict but to say so"):
        Blocks.verdict(Doc.Totals.zero)

      . assert(_ == List(Block.paragraph(t"No tests were run.")))

    suite(m"Progress"):
      def observed(suite: Text, tests: Int, millis: Long): RunRecord.Suite =
        RunRecord.Suite
          ( suite, true, at(1000L), at(1000L + millis), RunRecord.Totals(tests, 0, 0, 0), Unset,
            false )

      def forecastDirectory(): Path on Linux = scratch()

      val classpath = t"/build/tests.jar:/build/lib.jar"

      test(m"a classpath with no forecast loads empty"):
        Forecasts.load(classpath, forecastDirectory()).size

      . assert(_ == 0)

      val observations: List[RunRecord.Suite] =
        List(observed(t"a.Tests", 120, 4000L), observed(t"b.Tests", 30, 1000L))

      // A forecast file was named by a SHA-256 digest of its classpath before it was named by
      // a Blake3 one: what an earlier Fume kept is read, and what is learnt is added to it.
      test(m"a forecast an earlier fume kept under its former name is still read"):
        val directory = forecastDirectory()
        Forecasts.former(directory, classpath).write(t"a.Tests\t7\t250\n")
        val former = Forecasts.load(classpath, directory)
        Forecasts.save(classpath, List(observed(t"b.Tests", 3, 100L)), directory)
        val latter = Forecasts.load(classpath, directory)
        (former(t"a.Tests"), former.size, latter(t"a.Tests"), latter(t"b.Tests"))

      . assert:
          _ ==
            ( Forecasts.Observation(7, Duration(250L)), 1,
              Forecasts.Observation(7, Duration(250L)), Forecasts.Observation(3, Duration(100L)) )

      test(m"a forecast is kept in a file named by the Blake3 digest of its classpath"):
        val directory = forecastDirectory()
        Forecasts.save(classpath, observations, directory)
        unsafely(directory / t"${pyrocosm.Digests.of(classpath)}.tsv").existent()

      . assert(_ == true)

      test(m"a saved run is read back, suite by suite"):
        val directory = forecastDirectory()
        Forecasts.save(classpath, observations, directory)
        val forecast = Forecasts.load(classpath, directory)
        (forecast(t"a.Tests"), forecast(t"b.Tests"), forecast(t"c.Tests"))

      . assert:
          _ ==
            ( Forecasts.Observation(120, Duration(4000L)),
              Forecasts.Observation(30, Duration(1000L)),
              Unset )

      test(m"a later run of one suite refines that line and keeps the others"):
        val directory = forecastDirectory()
        Forecasts.save(classpath, observations, directory)
        Forecasts.save(classpath, List(observed(t"b.Tests", 31, 1500L)), directory)
        val forecast = Forecasts.load(classpath, directory)
        (forecast(t"a.Tests"), forecast(t"b.Tests"))

      . assert:
          _ ==
            ( Forecasts.Observation(120, Duration(4000L)),
              Forecasts.Observation(31, Duration(1500L)) )

      test(m"a suite without totals teaches nothing, and different classpaths do not share"):
        val directory = forecastDirectory()
        val untotalled = RunRecord.Suite(t"a.Tests", true, at(0L), at(100L), Unset, Unset, false)
        Forecasts.save(classpath, List(untotalled), directory)
        Forecasts.save(t"/other.jar", List(observed(t"a.Tests", 5, 50L)), directory)
        Forecasts.load(classpath, directory).size

      . assert(_ == 0)

      def forecastOf(runs: RunRecord.Suite*): Forecasts.Forecast =
        val directory = forecastDirectory()
        Forecasts.save(classpath, runs, directory)
        Forecasts.load(classpath, directory)

      // A forecast of suites `a` and `b`, of 100 and 50 tests.
      def forecastAb(): Forecasts.Forecast =
        forecastOf(observed(t"a", 100, 1000L), observed(t"b", 50, 500L))

      test(m"the forecast total sums the known suites exactly"):
        val progress = Progress(List(t"a", t"b"), forecastAb(), Map())
        (progress.forecastTotal, progress.approximate)

      . assert(_ == (150, false))

      test(m"an unknown suite contributes the mean of the known, and marks the total approximate"):
        val progress = Progress(List(t"a", t"b", t"c"), forecastAb(), Map())
        (progress.forecastTotal, progress.approximate)

      . assert(_ == (225, true))

      test(m"a suite the forecast has not seen counts the tests the index declares for it"):
        val progress =
          Progress(List(t"a", t"b"), forecastOf(observed(t"a", 100, 1000L)), Map(t"b" -> 7))

        (progress.forecastTotal, progress.approximate)

      . assert(_ == (107, true))

      test(m"declared counts stand in for the forecast, and suffice with no forecast at all"):
        ( Progress(List(t"a", t"b"), forecastAb(), Map(t"a" -> 3, t"b" -> 0)).forecastTotal,
          Progress(List(t"a"), Forecasts.Forecast.empty, Map(t"a" -> 12)).forecastTotal )

      . assert(_ == (3, 12))

      test(m"with no forecast at all there is no total and no time left"):
        val progress = Progress(List(t"a", t"b"), Forecasts.Forecast.empty)
        (progress.forecastTotal, progress.remaining(at(0L)))

      . assert(_ == (Unset, Unset))

      test(m"time left is the unfinished suites' forecast, the current one net of time elapsed"):
        val forecast =
          forecastOf
            ( observed(t"a", 10, 1000L), observed(t"b", 10, 2000L), observed(t"c", 10, 3000L) )

        val progress = Progress(List(t"a", t"b", t"c"), forecast, Map())
        progress.begin(t"a", at(0L))
        progress.end(t"a", at(1000L))
        progress.begin(t"b", at(1000L))
        progress.remaining(at(1500L))

      . assert(_ == Duration(4500L))

      test(m"a slow start scales the estimate, clamped to at most double"):
        val forecast = forecastOf(observed(t"a", 10, 1000L), observed(t"b", 10, 1000L))
        val progress = Progress(List(t"a", t"b"), forecast, Map())
        progress.begin(t"a", at(0L))
        progress.end(t"a", at(5000L))
        progress.begin(t"b", at(5000L))
        progress.remaining(at(5000L))

      . assert(_ == Duration(2000L))

      test(m"a fast start scales the estimate, clamped to at least half"):
        val forecast = forecastOf(observed(t"a", 10, 1000L), observed(t"b", 10, 1000L))
        val progress = Progress(List(t"a", t"b"), forecast, Map())
        progress.begin(t"a", at(0L))
        progress.end(t"a", at(100L))
        progress.begin(t"b", at(100L))
        progress.remaining(at(100L))

      . assert(_ == Duration(500L))

      test(m"the caption names the suite in flight, the tests of the total and the time left"):
        val forecast = forecastOf(observed(t"a", 5000, 10000L), observed(t"b", 9000, 90000L))
        val progress = Progress(List(t"a", t"b", t"c"), forecast)
        progress.begin(t"a", at(0L))
        progress.end(t"a", at(10000L))
        progress.begin(t"b", at(10000L))
        progress.caption(6234, at(20000L))

      . assert(_ == t"suite 2/3 · 6,234 of ≈21,000 · about 2m 10s left")

      test(m"without a forecast the caption counts the tests done"):
        val progress = Progress(List(t"a", t"b"), Forecasts.Forecast.empty)
        progress.begin(t"a", at(0L))
        progress.caption(12, at(100L))

      . assert(_ == t"suite 1/2 · 12 done")

      test(m"budgets of an hour or more show hours and minutes"):
        Budget.show(3_720_000_000_000L)

      . assert(_ == t"1h 2m 0s")

    suite(m"Coverage"):
      // Two units — a class of four probes and one of a single probe — and three tests: one
      // reaching both branches of the first unit's `if`, one reaching only its method, and one
      // reaching nothing of either; the class body is reached outside any test. Each probe is
      // reached as many times as its count says.
      def probe(index: Int, kind: Text, line: Int, scope: Text): fume.Coverage.Probe =
        fume.Coverage.Probe(index, kind, t"src/casket.scala", line, 3, line, 20, scope)

      val casket: fume.Coverage.Subject =
        fume.Coverage.Subject
          ( 0,
            t"venice.Casket",
            List
              ( probe(0, t"class", 3, t"venice.Casket"),
                probe(1, t"method", 5, t"venice.Casket.choose"),
                probe(2, t"then", 6, t"venice.Casket.choose"),
                probe(3, t"else", 7, t"venice.Casket.choose") ) )

      val ring: fume.Coverage.Subject =
        fume.Coverage.Subject
          ( 1,
            t"venice.Ring",
            List
              ( fume.Coverage.Probe
                  ( 0, t"method", t"src/ring.scala", 4, 3, 4, 30, t"venice.Ring.give" ) ) )

      val record: fume.Coverage.Record =
        fume.Coverage.Record
          ( List(casket, ring),
            Map
              ( t"" -> List((0, 0, 1L)),
                t"venice/gold#0a48bc" -> List((0, 1, 3L), (0, 2, 2L)),
                t"venice/lead#1b59cd" -> List((0, 1, 1L)),
                t"venice/silver#2c6ade" -> Nil ) )

      test(m"a record is read back as it was written"):
        val read: fume.Coverage.Record = fume.Coverage.parse(fume.Coverage.serialize(record))
        (read.subjects, read.reached(t"venice/gold#0a48bc"), read.reached(t""))

      . assert(_ == (List(casket, ring), List((0, 1, 3L), (0, 2, 2L)), List((0, 0, 1L))))

      test(m"a record written without counts reads each probe as reached once"):
        val text: Text = fume.Coverage.serialize(record).sub(t":3 0:2:2", t" 0:2")
        fume.Coverage.parse(text).reached(t"venice/gold#0a48bc")

      . assert(_ == List((0, 1, 1L), (0, 2, 1L)))

      test(m"a test's key is its path and its id"):
        fume.Coverage.key:
          TestEvent.Ref(t"0a48bc", t"gold", Unset, List(t"venice", t"gold"), t"", 1)

      . assert(_ == t"venice/gold#0a48bc")

      test(m"a file's coverage counts what tests reach, apart from what only others do"):
        fume.Coverage.report(record).filter(_.starts(t"coverage of"))

      . assert:
          _ ==
            List
              ( t"coverage of src/casket.scala: tests reach 2 of 4 probes (50%); 1 more only " +
                  t"outside any test",
                t"coverage of src/ring.scala: tests reach 0 of 1 probes (0%)" )

      test(m"what nothing reached is listed by where it is"):
        fume.Coverage.report(record).filter(_.contains(t"  venice."))

      . assert:
          _ ==
            List
              ( t"    7:3       else    venice.Casket.choose",
                t"    4:3       method  venice.Ring.give" )

      test(m"the tests which reach it are listed with how much each reaches, most first"):
        fume.Coverage.report(record).filter(_.contains(t"venice/"))

      . assert:
          _ == List(t"      2 venice/gold#0a48bc", t"      1 venice/lead#1b59cd")

      test(m"a record no test reached says so"):
        val idle: fume.Coverage.Record = fume.Coverage.Record(List(ring), Map())
        fume.Coverage.report(idle).last

      . assert(_ == t"no test reached any of it")

    suite(m"Coverage terms"):
      // A classpath of two libraries: `venice`, with two classes, a file of top-level
      // definitions and a class in a package within it; and `belmont`, with one class.
      val census: fume.Coverage.Census =
        fume.Coverage.Census
          ( List
              ( t"venice.Casket", t"venice.Ring", t"venice.venice_core$$package",
                t"venice.rialto.Bridge", t"belmont.Portia" ),
            List
              ( t"venice.Casket" -> t"lib/venice/src/core/venice.Casket.scala",
                t"venice.Ring" -> t"lib/venice/src/core/venice.Ring.scala",
                t"venice.venice_core$$package" -> t"lib/venice/src/core/venice_core.scala",
                t"venice.rialto.Bridge" -> t"lib/venice/src/rialto/venice.Bridge.scala",
                t"belmont.Portia" -> t"lib/belmont/src/core/belmont.Portia.scala" ) )

      val venice: List[Text] =
        List
          ( t"venice.Casket", t"venice.Ring", t"venice.venice_core$$package",
            t"venice.rialto.Bridge" )

      def resolve(term: Text): List[Text] = fume.Coverage.resolve(term, census)

      test(m"a class's name is the class"):
        resolve(t"venice.Casket")

      . assert(_ == List(t"venice.Casket"))

      test(m"a name within a class is the class"):
        resolve(t"venice.Casket.choose")

      . assert(_ == List(t"venice.Casket"))

      test(m"a package's name is everything in it, and in the packages within it"):
        resolve(t"venice")

      . assert(_ == venice)

      test(m"a name nothing has is not taken for the package around it"):
        resolve(t"venice.Caskets")

      . assert(_ == Nil)

      test(m"a star stays within a package"):
        resolve(t"venice.*")

      . assert(_ == venice.keep(3))

      test(m"two stars reach the packages within"):
        resolve(t"venice.**")

      . assert(_ == venice)

      test(m"a glob may be over any part of a name"):
        (resolve(t"*.R*"), resolve(t"**.[BP]*"))

      . assert(_ == (List(t"venice.Ring"), List(t"venice.rialto.Bridge", t"belmont.Portia")))

      test(m"a source file is named by as much of the end of its path as tells it apart"):
        List
          ( resolve(t"lib/venice/src/core/venice.Ring.scala"),
            resolve(t"venice.Ring.scala"),
            resolve(t"/home/work/lib/venice/src/core/venice.Ring.scala") )

      . assert(_ == List.fill(3)(List(t"venice.Ring")))

      test(m"a directory is every source file below it"):
        (resolve(t"lib/venice"), resolve(t"lib/venice/"), resolve(t"src/rialto"))

      . assert(_ == (venice, venice, List(t"venice.rialto.Bridge")))

      test(m"part of a directory's name is not the directory"):
        resolve(t"lib/ven")

      . assert(_ == Nil)

      test(m"a glob over paths matches source files"):
        (resolve(t"lib/venice/**/*.scala"), resolve(t"src/core/*.Ring.scala"))

      . assert(_ == (venice, List(t"venice.Ring")))

      test(m"a census reads a directory's classes and the sources they record"):
        val root = scratch()
        (root / "fume").create[Directory]()

        java.nio.file.Files.write
          ( java.nio.file.Path.of(root.encode.s, "fume", "Tiny.tasty"),
            Tiny.getClass.getResourceAsStream("/fume/Tiny.tasty").nn.readAllBytes() )

        val read: fume.Coverage.Census =
          fume.Coverage.census(LocalClasspath(List(Classpath.Entry.Directory(root.encode))*))

        (read.names, read.sources.map { (name, source) => (name, source.ends(t"fume.Tiny.scala")) })

      . assert(_ == (List(t"fume.Tiny"), List((t"fume.Tiny", true))))

      def complete(word: Text): List[Text] = texts(Suggest.coverage(word, census))

      test(m"an empty word completes to the outermost packages and source directories"):
        complete(t"")

      . assert(_ == List(t"venice", t"belmont", t"lib/"))

      test(m"a package is left incomplete, for what is within it to follow"):
        Suggest.coverage(t"ven", census).map: suggestion =>
          (suggestion.text, suggestion.incomplete, suggestion.description)

      . assert(_ == List((t"venice", true, t"a package of 4 classes")))

      test(m"within a package, its classes and packages are offered, but no file's own class"):
        complete(t"venice.")

      . assert(_ == List(t"venice.Casket", t"venice.Ring", t"venice.rialto"))

      test(m"a class is described by its source file"):
        Suggest.coverage(t"venice.C", census).map: suggestion =>
          (suggestion.text, suggestion.incomplete, suggestion.description)

      . assert:
          _ == List((t"venice.Casket", false, t"lib/venice/src/core/venice.Casket.scala"))

      test(m"a path completes a directory at a time"):
        (complete(t"lib/"), complete(t"lib/venice/src/"))

      . assert:
          _ ==
            ( List(t"lib/belmont/", t"lib/venice/"),
              List(t"lib/venice/src/core/", t"lib/venice/src/rialto/") )

      test(m"a source file is described by the classes compiled from it"):
        Suggest.coverage(t"lib/venice/src/rialto/", census).map: suggestion =>
          (suggestion.text, suggestion.incomplete, suggestion.description)

      . assert:
          _ == List((t"lib/venice/src/rialto/venice.Bridge.scala", false, t"venice.rialto.Bridge"))

      test(m"an absolute source path completes from its root"):
        val absolute: fume.Coverage.Census =
          fume.Coverage.Census
            ( List(t"venice.Ring"), List(t"venice.Ring" -> t"/work/src/venice.Ring.scala") )

        (texts(Suggest.coverage(t"", absolute)), texts(Suggest.coverage(t"/", absolute)))

      . assert(_ == (List(t"venice", t"/"), List(t"/work/")))

      test(m"a glob has no completions"):
        complete(t"venice.*")

      . assert(_ == Nil)

    suite(m"Relay"):
      // The wire format between a controller and a worker: every message shape must survive
      // the round trip through the derived BinTEL codec, since a worker built from a different
      // fume decodes exactly these bytes.
      def roundTrip(message: Relay): Relay = Relay.codec.decode(Relay.codec.encode(message))

      test(m"a plan round-trips with its entries, suites and selection"):
        val entries =
          List
            ( pyrocosm.Blobs.Entry(t"ab"*32, true, t"out/classes"),
              pyrocosm.Blobs.Entry(t"cd"*32, false, t"lib.jar") )

        roundTrip(Relay.Plan(entries, List(t"a.Tests"), List(t"kind:bench"), t"0.5"))

      . assert:
          _ ==
            Relay.Plan
              ( List
                  ( pyrocosm.Blobs.Entry(t"ab"*32, true, t"out/classes"),
                    pyrocosm.Blobs.Entry(t"cd"*32, false, t"lib.jar") ),
                List(t"a.Tests"),
                List(t"kind:bench"),
                t"0.5" )

      test(m"a plan with no max-load and no selection round-trips"):
        roundTrip(Relay.Plan(Nil, List(t"a.Tests"), Nil, Unset))

      . assert(_ == Relay.Plan(Nil, List(t"a.Tests"), Nil, Unset))

      test(m"the digests a worker needs round-trip"):
        roundTrip(Relay.Need(List(t"ab"*32, t"cd"*32)))

      . assert(_ == Relay.Need(List(t"ab"*32, t"cd"*32)))

      test(m"an empty need round-trips as empty"):
        roundTrip(Relay.Need(Nil))

      . assert(_ == Relay.Need(Nil))

      test(m"a blob's digest, offset and last flag round-trip"):
        roundTrip(Relay.Blob(t"ef"*32, 1048576, true))

      . assert(_ == Relay.Blob(t"ef"*32, 1048576, true))

      test(m"the messages carrying no payload round-trip"):
        List(roundTrip(Relay.Start), roundTrip(Relay.Abort), roundTrip(Relay.Done))

      . assert(_ == List(Relay.Start, Relay.Abort, Relay.Done))

      test(m"a suite's beginning and its frame announcement round-trip"):
        (roundTrip(Relay.Began(t"a.Tests")), roundTrip(Relay.Frame(t"a.Tests")))

      . assert(_ == (Relay.Began(t"a.Tests"), Relay.Frame(t"a.Tests")))

      test(m"captured output round-trips, newlines and all"):
        roundTrip(Relay.Captured(t"a.Tests", t"one\ntwo\n", t""))

      . assert(_ == Relay.Captured(t"a.Tests", t"one\ntwo\n", t""))

      test(m"each way a suite can end round-trips"):
        List(roundTrip(Relay.Ended(t"a.Tests", Relay.completed, 0, t"")),
             roundTrip(Relay.Ended(t"a.Tests", Relay.failed, 2, t"a trace")),
             roundTrip(Relay.Ended(t"a.Tests", Relay.legacy, 2, t"")))

      . assert:
          _ == List(Relay.Ended(t"a.Tests", Relay.completed, 0, t""),
                    Relay.Ended(t"a.Tests", Relay.failed, 2, t"a trace"),
                    Relay.Ended(t"a.Tests", Relay.legacy, 2, t""))

      test(m"a rejection round-trips with its code and its reason"):
        roundTrip(Relay.Rejected(t"↯/f.31.1.3", t"the worker has no blob store"))

      . assert(_ == Relay.Rejected(t"↯/f.31.1.3", t"the worker has no blob store"))

      // The controller reports a rejection by one compound code: its own, carrying the worker's.
      test(m"a rejection's code is carried by the controller's"):
        FumeBolts.rejected(FumeBolts(FumeBolts.rejection, 3).text).label

      . assert(_ == t"↯/f.31.7.2/f.31.1.3")

      test(m"a rejection whose code cannot be parsed is reported by the controller's alone"):
        FumeBolts.rejected(t"not a code").label

      . assert(_ == t"↯/f.31.7.2")

      // The fingerprint names the protocol in the handshake, so a worker whose `Relay` differs
      // in any field, order or case refuses the connection rather than misreading it.
      test(m"the protocol fingerprint is 32 bytes, and stable across summonings"):
        (Relay.codec.fingerprint.length, Relay.codec.protocol == Relay.codec.protocol)

      . assert(_ == (32, true))

      test(m"the worker's default port is not the dashboard's"):
        Relay.port != fume.Dashboard.web.port

      . assert(_ == true)

    suite(m"A forked suite's temporary directory"):
      // An environment which can be enumerated, as an invocation's is.
      val outer: Environment = new Environment:
        def variable(name: Text): Optional[Text] =
          if name == t"HOME" then t"/home/user" else if name == t"TMPDIR" then t"/tmp" else Unset

        override def entries: Optional[Map[Text, Text]] =
          Map(t"HOME" -> t"/home/user", t"TMPDIR" -> t"/tmp")

      test(m"TMPDIR names the suite's directory, and other variables are the invocation's"):
        val environment = Scratches.environment(outer, t"/scratch/suite")
        (environment.variable(t"TMPDIR"), environment.variable(t"HOME"))

      . assert(_ == (t"/scratch/suite", t"/home/user"))

      test(m"a child process is given TMPDIR among the invocation's variables"):
        Scratches.environment(outer, t"/scratch/suite").entries.let: entries =>
          (entries.at(t"TMPDIR"), entries.at(t"HOME"))

      . assert(_ == (t"/scratch/suite", t"/home/user"))

      test(m"the directory exists while the suite runs, and is deleted once it has ended"):
        given Environment = outer

        val (existed, directory) =
          Scratches.lend: (scratch, _) =>
            val path = java.nio.file.Path.of(scratch.s).nn
            java.nio.file.Files.writeString(path.resolve("left-behind"), "data")
            (java.nio.file.Files.isDirectory(path), scratch)

        (existed, java.nio.file.Files.exists(java.nio.file.Path.of(directory.s)))

      . assert(_ == (true, false))

      test(m"the directory is deleted when the suite's run fails"):
        given Environment = outer
        var directory: Text = t""

        try
          Scratches.lend: (scratch, _) =>
            directory = scratch
            panic(m"the suite's JVM could not be started")
        catch case _: Throwable => ()

        java.nio.file.Files.exists(java.nio.file.Path.of(directory.s))

      . assert(_ == false)

    suite(m"The static index of tests"):
      // One source file's index, as the beneficence plugin writes it: a suite with a test at
      // its root, a group with a moniker holding a tagged benchmark over axes and a test whose
      // name has a runtime part, a call to a method whose tests hang from its parameter, a
      // nested suite, and an `impromptu` block.
      val document: Text =
        List
          ( t"# probably tests 1",
            t"# source: /src/jacinta_test.scala",
            t"suite\tjacinta.Tests\tjson\tJacinta tests\t10",
            t"test\tjson\t\t\tcheck\tparses a number\t\t\t12\t",
            t"group\tjson\t\t\tParsing and/or printing\tparsing\t14",
            t"test\tjson\t\tParsing and\\/or printing\tbench\tparse a document\tparseDocument\t" +
              t"slow,io\t15\tspread",
            t"test\tjson\t\tParsing and\\/or printing\tcheck\tcase \\* parses\t\t\t17\t",
            t"call\tjson\t\tParsing and\\/or printing\tjacinta.Tests.shared\t19",
            t"test\tjson\tjacinta.Tests.shared\t\tcheck\tshared by two groups\t\t\t30\t",
            t"nest\tjson\t\t\tjacinta.Other\t21",
            t"open\tjson\t\t\t23",
            t"suite\tjacinta.Other\tother-tests\tOther tests\t40",
            t"test\tother-tests\t\t\tcheck\tnested\t\t\t42\t" )

        . join(t"\n")

      val index: Index = Index.parse(document)
      val tests: List[Index.Test] = index.tests(t"jacinta.Tests")
      def nth(count: Int): Optional[Index.Test] = tests.skip(count).head

      // `probably.Test.Id#id`, from the names alone.
      def id(above: List[Text], name: Text): Text =
        val sum: Int = above.fold(0): (sum, name) => sum + name.s.hashCode
        String.format("%06x", Int.box((sum ^ name.s.hashCode) & 0xffffff)).nn.tt

      // The plugin's second format: a line placed from a suite's root leaves the topic empty,
      // the suite being the one whose body it is within; everything else is as before.
      val document2: Text =
        List
          ( t"# probably tests 2",
            t"# source: /src/jacinta_test.scala",
            t"suite\tjacinta.Tests\tjson\tJacinta tests\t10",
            t"test\t\t\t\tcheck\tparses a number\t\t\t12\t",
            t"group\t\t\t\tParsing and/or printing\tparsing\t14",
            t"test\t\t\tParsing and\\/or printing\tbench\tparse a document\tparseDocument\t" +
              t"slow,io\t15\tspread",
            t"test\t\t\tParsing and\\/or printing\tcheck\tcase \\* parses\t\t\t17\t",
            t"call\t\t\tParsing and\\/or printing\tjacinta.Tests.shared\t19",
            t"test\tjson\tjacinta.Tests.shared\t\tcheck\tshared by two groups\t\t\t30\t",
            t"nest\t\t\t\tjacinta.Other\t21",
            t"open\t\t\t\t23",
            t"suite\tjacinta.Other\tother-tests\tOther tests\t40",
            t"test\t\t\t\tcheck\tnested\t\t\t42\t" )

        . join(t"\n")

      test(m"the second format, with root-level topics left empty, lists the same tests"):
        val index2: Index = Index.parse(document2)

        ( index2.tests(t"jacinta.Tests") == tests,
          index2.open(t"jacinta.Tests"),
          index2.tests(t"jacinta.Other").map(_.path.join(t" / ")) )

      . assert(_ == (true, 1, List(t"other-tests / nested")))

      test(m"a suite's tests are listed in order, each under its groups by moniker"):
        tests.map(_.path.join(t" / "))

      . assert:
          _ ==
            List
              ( t"json / parses a number",
                t"json / parsing / parseDocument",
                t"json / parsing / case * parses",
                t"json / parsing / shared by two groups",
                t"other-tests / nested" )

      test(m"a test's id is computed from its name and the names above it"):
        (tests.head.let(_.id), nth(1).let(_.id))

      . assert:
          _ == ( id(List(t"Jacinta tests"), t"parses a number"),
                 id(List(t"Jacinta tests", t"Parsing and/or printing"), t"parse a document") )

      test(m"a test reached through a method call is placed where the call is"):
        nth(3).let(_.id)

      . assert(_ == id(List(t"Jacinta tests", t"Parsing and/or printing"), t"shared by two groups"))

      test(m"a suite invoked within another reports under its own name"):
        tests.last.let(_.id)

      . assert(_ == id(List(t"Other tests"), t"nested"))

      test(m"a test's kind, tags, declaration site and spread are kept"):
        nth(1).let: test => (test.kind, test.tags, test.file, test.line, test.spread)

      . assert(_ == (t"bench", List(t"slow", t"io"), t"/src/jacinta_test.scala", 15, true))

      val fixed: (Boolean, Boolean) = (false, false)

      test(m"a name with a runtime part is dynamic and has no id"):
        tests.map: test => (test.dynamic, test.id == t"")

      . assert(_ == List(fixed, fixed, (true, true), fixed, fixed))

      test(m"an impromptu block is counted, and a suite outside the index is unknown"):
        ( index.open(t"jacinta.Tests"),
          index.knows(t"jacinta.Tests"),
          index.knows(t"reach.Absent") )

      . assert(_ == (1, true, false))

      test(m"a schedule row carries the wire ref of the test"):
        nth(1).let(_.scheduled.ref).let: ref => (ref.name, ref.moniker, ref.path, ref.line)

      . assert:
          _ == ( t"parse a document",
                 t"parseDocument",
                 List(t"json", t"parsing", t"parseDocument"),
                 15 )

      test(m"a listing line shows the id, the kind and the path, and dots for a missing id"):
        (nth(1).let(_.listing), nth(2).let(_.listing))

      . assert:
          _ ==
            ( t"${id(List(t"Jacinta tests", t"Parsing and/or printing"), t"parse a document")}  " +
              t"bench  json/parsing/parseDocument",
              t"······  test  json/parsing/case * parses" )

      test(m"a suite is selected by its id, given or derived, and its title is its name"):
        ( admitted(t"json").size,
          admitted(t"other-tests"),
          admitted(t"json/parsing/*").size,
          tests.head.let(_.links.head.let { link => (link.name, link.moniker) }) )

      . assert(_ == (4, List(t"nested"), 3, (t"Jacinta tests", t"json")))

      def admitted(terms: Text*): List[Text] =
        tests.filter(Index.admits(_, terms)).map: test =>
          test.links.last.let(_.name).or(t"")

      // Two suites, one given its id and one whose id is only what its title derives: a test
      // within two groups nobody named, and a group with a moniker holding a test without one
      // and a test with.
      val named: Index =
        Index.parse:
          List
            ( t"# probably tests 1",
              t"# source: /src/parasite_test.scala",
              t"suite\tpool.Tests\tthreads\tParasite Tests\t1",
              t"test\tthreads\t\tPooled supervisor/Task error handling\tcheck\t" +
                t"Awaiting a cancelled task raises Cancelled\t\t\t3\t",
              t"group\tthreads\t\t\tTiming\ttiming\t5",
              t"test\tthreads\t\tTiming\tcheck\tsleeps\t\t\t6\t",
              t"test\tthreads\t\tTiming\tcheck\twakes\twakes\t\t7\t",
              t"suite\thoney.Tests\thoneycomb-tests\tHoneycomb Tests\t1",
              t"test\thoneycomb-tests\t\t\tcheck\trenders\t\t\t3\t" )

          . join(t"\n")

      val chains: List[Index.Test] = named.tests(t"pool.Tests") + named.tests(t"honey.Tests")
      val awaiting: Text = t"Awaiting a cancelled task raises Cancelled"

      val cancelled: Text =
        id(List(t"Parasite Tests", t"Pooled supervisor", t"Task error handling"), awaiting)

      val timing: Text = id(List(t"Parasite Tests"), t"Timing")
      val sleeps: Text = id(List(t"Parasite Tests", t"Timing"), t"sleeps")
      val wakes: Text = id(List(t"Parasite Tests", t"Timing"), t"wakes")
      val renders: Text = id(List(t"Honeycomb Tests"), t"renders")

      test(m"a suite's id is its moniker unless it is what its title derives"):
        ( Index.derive(t"Honeycomb Tests"),
          Index.derive(t" — "),
          chains.head.let(_.links.head.let(_.written)),
          chains.last.let(_.links.head.let(_.written)).absent )

      . assert(_ == (t"honeycomb-tests", t"suite", t"threads", true))

      test(m"a bare word completes to the monikers alone"):
        cores(Suggest.terms(t"", chains))

      . assert(_ == List(t"threads"))

      test(m"a typed word completes to the monikers and the ids which begin with it"):
        ( cores(Suggest.terms(t"t", chains)),
          cores(Suggest.terms(t"h", chains)),
          cores(Suggest.terms(cancelled.keep(3), chains)).has(cancelled) )

      . assert(_ == (List(t"threads", t"timing"), List(t"honeycomb-tests"), true))

      test(m"a test is described by every name down to it"):
        Suggest.terms(cancelled, chains).head.let(_.description)

      . assert(_ == t"Parasite Tests → Pooled supervisor → Task error handling → $awaiting")

      test(m"a scope completes to what is below it, described from there"):
        Suggest.terms(t"threads/", chains).map: suggestion =>
          (suggestion.text, suggestion.description, suggestion.incomplete)

      . assert:
          _ ==
            List
              ( ( t"threads/$cancelled",
                  t"Pooled supervisor → Task error handling → $awaiting",
                  false ),
                (t"threads/timing", t"Timing", true) )

      test(m"a deeper scope completes to its own tests, by moniker where there is one"):
        ( Suggest.terms(t"threads/timing/", chains).map { s => (s.core, s.description) },
          texts(Suggest.terms(t"threads/w", chains)) )

      . assert(_ == (List((sleeps, t"sleeps"), (t"wakes", t"wakes")), List(t"threads/wakes")))

      test(m"a scoped path resolves to the ids it leads to, and anything else is kept"):
        named.resolve:
          List(t"threads/$cancelled", t"threads/timing/", t"threads/timing/wakes",
               t"honeycomb-tests/$renders", t"not:threads/timing", t"threads/nowhere",
               t"not:threads/nowhere", t"json/**", t"wakes", t"kind:bench")

      . assert:
          _ == List(cancelled, timing, wakes, renders, t"not:$timing", t"threads/nowhere",
                    t"not:threads/nowhere", t"json/**", t"wakes", t"kind:bench")

      test(m"a resolved scoped path reaches the one suite it is within"):
        named.entries
          ( List(t"pool.Tests", t"honey.Tests"), named.resolve(List(t"threads/$cancelled")) )

      . assert(_ == List(t"pool.Tests"))

      test(m"no terms admit everything, and the terms that are not selections are ignored"):
        (admitted().size, admitted(t"--workers=1", t"--scale=2").size)

      . assert(_ == (5, 5))

      test(m"a moniker, an id and a glob each identify tests, and they union"):
        ( admitted(t"parseDocument"),
          admitted(id(List(t"Jacinta tests"), t"parses a number")),
          admitted(t"other-tests"),
          admitted(t"parsing", t"nest*") )

      . assert:
          _ == ( List(t"parse a document"),
                 List(t"parses a number"),
                 List(t"nested"),
                 List(t"parse a document", t"case * parses", t"shared by two groups", t"nested") )

      test(m"kinds and tags narrow, exclusions subtract, and an axis constraint admits"):
        ( admitted(t"kind:bench"),
          admitted(t"tag:io,fast"),
          admitted(t"tag:slow", t"tag:fast"),
          admitted(t"parsing", t"not:kind:bench", t"not:shared*"),
          admitted(t"kind:bench", t"N=4..") )

      . assert:
          _ == ( List(t"parse a document"),
                 List(t"parse a document"),
                 Nil,
                 List(t"case * parses"),
                 List(t"parse a document") )

      // A classpath of entry suites, for which of them a selection must run: one invoking
      // another entry suite from its body; one with only a benchmark; one with only an
      // `impromptu` block; one whose only test's name is computed; and one which calls a
      // method with an `impromptu` block hanging from its parameter.
      val reach: Text =
        List
          ( t"# probably tests 2",
            t"# source: /src/reach_test.scala",
            t"suite\treach.Parsing\tparsing\tParsing tests\t10",
            t"test\t\t\t\tcheck\tparses a number\t\t\t12\t",
            t"nest\t\t\t\treach.Nested\t14",
            t"suite\treach.Nested\tnested\tNested tests\t20",
            t"test\t\t\t\tcheck\tnested test\t\t\t22\t",
            t"suite\treach.Benches\tbenches\tBench tests\t30",
            t"test\t\t\t\tbench\truns fast\t\tfast\t32\t",
            t"suite\treach.Sealed\tsealed\tSealed tests\t40",
            t"open\t\t\t\t42",
            t"suite\treach.Dynamic\tdynamic\tDynamic tests\t50",
            t"test\t\t\t\tcheck\tcase \\* parses\t\t\t52\t",
            t"suite\treach.Caller\tcaller\tCaller tests\t60",
            t"call\t\t\t\treach.Caller.helper\t62",
            t"open\tT\treach.Caller.helper\t\t64" )

        . join(t"\n")

      val reached: Index = Index.parse(reach)

      val entries: List[Text] =
        List(t"reach.Parsing", t"reach.Nested", t"reach.Benches", t"reach.Sealed", t"reach.Dynamic",
             t"reach.Caller", t"reach.Absent")

      def runs(terms: Text*): List[Text] =
        reached.entries(entries, terms).map(_.skip(6))

      test(m"no terms, or settings alone, reach every suite"):
        (runs(), runs(t"--workers=1", t"--scale=2"))

      . assert(_ == (entries.map(_.skip(6)), entries.map(_.skip(6))))

      test(m"an id reaches its suite, and the suites the index cannot rule out"):
        runs(id(List(t"Parsing tests"), t"parses a number"))

      . assert(_ == List(t"Parsing", t"Sealed", t"Dynamic", t"Caller", t"Absent"))

      test(m"a nested suite which is an entry point is reached on its own"):
        (runs(t"nested"), reached.entries(entries.filter(_ != t"reach.Nested"), List(t"nested")))

      . assert:
          _ == ( List(t"Nested", t"Sealed", t"Caller", t"Absent"),
                 List(t"reach.Parsing", t"reach.Sealed", t"reach.Caller", t"reach.Absent") )

      test(m"a computed name is ruled out by what is fixed around its holes, and no more"):
        ( runs(t"case*"), runs(t"*parses"), runs(t"dynamic/**"), runs(t"*/case *"),
          runs(t"*fails"), runs(t"other/**"), runs(t"parsing") )

      . assert:
          _ == ( List(t"Sealed", t"Dynamic", t"Caller", t"Absent"),
                 List(t"Sealed", t"Dynamic", t"Caller", t"Absent"),
                 List(t"Sealed", t"Dynamic", t"Caller", t"Absent"),
                 List(t"Sealed", t"Dynamic", t"Caller", t"Absent"),
                 List(t"Sealed", t"Caller", t"Absent"),
                 List(t"Sealed", t"Caller", t"Absent"),
                 List(t"Parsing", t"Sealed", t"Caller", t"Absent") )

      test(m"an exclusion rules out a computed name only when it certainly applies"):
        (runs(t"not:dynamic"), runs(t"not:case*"), runs(t"not:kind:check"))

      . assert:
          _ == ( List(t"Parsing", t"Nested", t"Benches", t"Sealed", t"Caller", t"Absent"),
                 entries.map(_.skip(6)),
                 List(t"Benches", t"Sealed", t"Caller", t"Absent") )

      test(m"a kind or a tag rules out a suite, even one with computed names"):
        (runs(t"kind:bench"), runs(t"kind:bench", t"tag:fast"), runs(t"kind:bench", t"tag:slow"))

      . assert:
          _ == ( List(t"Benches", t"Sealed", t"Caller", t"Absent"),
                 List(t"Benches", t"Sealed", t"Caller", t"Absent"),
                 List(t"Sealed", t"Caller", t"Absent") )

      test(m"a glob reaches by path, an exclusion subtracts, and an axis constraint reaches all"):
        (runs(t"parsing/*"), runs(t"not:parsing"), runs(t"N=4.."))

      . assert:
          _ == ( List(t"Parsing", t"Sealed", t"Caller", t"Absent"),
                 entries.map(_.skip(6)).filter(_ != t"Parsing"),
                 entries.map(_.skip(6)) )

      test(m"an impromptu block behind a method call is counted as open"):
        ( reached.open(t"reach.Caller"),
          reached.open(t"reach.Sealed"),
          reached.open(t"reach.Parsing") )

      . assert(_ == (1, 1, 0))

    // A tagged, axial test of fume's own, so that `fume list --axes`, `tag:selection` and
    // `scale=` completion can be exercised against this very suite.
    test(m"the factor scales with the budget", n"selection")
    . over(Axis(t"scale")(1L, 2L, 4L)): scale =>
        Budget.factor(100_000_000_000L*scale, 100_000_000_000L)

    . assert: (scale, factor) => factor == t"$scale.000000000"

    suite(m"A program of suites"):
      test(m"a command is its words, and a quoted part is one word, or part of one"):
        ( Program.words(t"node --stack-size=4000 out/suites.js"),
          Program.words(t"  adb exec-out 'CLASSPATH=/data/a b.apk app_process' \"\" x'y z'  ") )

      . assert: words =>
          words ==
            ( List(t"node", t"--stack-size=4000", t"out/suites.js"),
              List(t"adb", t"exec-out", t"CLASSPATH=/data/a b.apk app_process", t"", t"xy z") )

      test(m"a file is run by what runs such a file, and its name says where"):
        def shape(text: Text): Optional[(Text, Text)] =
          Program(text, Unset).let: program => (program.command.head.or(t""), program.platform)

        (shape(t"out/suites.js"), shape(t"out/suites.wasm"), shape(t"out/suites"), shape(t" "))

      . assert: shapes =>
          shapes ==
            ( (t"node", t"js"), (t"wasmtime", t"wasi"), (t"out/suites", t"native"), Unset )

      test(m"a command is run as it is written, under the platform it is given"):
        Program(t"adb exec-out app_process / my.Main", t"android").let: program =>
          (program.command.size, program.platform)

      . assert(_ == (5, t"android"))

      // A program which answers as one of Probably's does, without being one: a script which
      // names a suite, and writes the frames that suite streams from this JVM.
      test(m"a program names its suites, and its frames are read as a forked suite's are"):
        import probates.cancelProbate
        import threads.platformThreads
        given WorkingDirectory = () => t"/"
        given Environment = name => if name == t"PATH" then t"/usr/bin:/bin" else Unset

        val output = java.io.ByteArrayOutputStream()
        probably.Streamer.stream(t"fume.Tiny", t"", output)

        Scratches.lend: (scratch, _) =>
          val directory = java.nio.file.Path.of(scratch.s).nn
          val frames = directory.resolve("frames.bin").nn
          val script = directory.resolve("suites").nn
          java.nio.file.Files.write(frames, output.toByteArray.nn)

          java.nio.file.Files.writeString
            ( script,
              s"#!/bin/sh\nif [ \"$$1\" = --suites ]; then echo fume.Tiny; else cat '$frames'; fi\n" )

          script.toFile.nn.setExecutable(true)

          // The threads the program is read on are ended before the test's value is had, so
          // they are not the test's to account for.
          scala.caps.unsafe.unsafeDiscardUses:
            supervise:
              Program(script.toString.tt, Unset).let: program =>
                val outcomes: scala.collection.mutable.ListBuffer[Text] =
                  scala.collection.mutable.ListBuffer()

                val sink: EventStream.Sink =
                  EventStream.Sink.decoding:
                    case completed: TestEvent.TestCompleted =>
                      outcomes.append(completed.outcome.outcome)

                    case _ =>
                      ()

                val outcome: Optional[EventStream.Outcome] =
                  program.frames(t"fume.Tiny", Nil)(sink, () => false, (_, _) => ())

                (program.suites(), outcomes.toList.to(List), outcome)

      . assert: result =>
          result ==
            ( List(t"fume.Tiny"), List(t"pass", t"pass"), EventStream.Outcome.Completed(0) )

    suite(m"Runs, records and the MCP server"):
      import charsets.utf8Charset
      import formatting.compactJsonFormatting
      import probates.cancelProbate
      import textSanitizers.skipSanitizer
      import threads.platformThreads

      def record(id: Text, suites: List[RunRecord.Suite], outcome: Optional[Text]): RunRecord =
        RunRecord
          ( id, t"0.8.0", t"/work/project", t"claude", t"123", t"laptop", at(1_700_000_000_000L),
            outcome.let { _ => at(1_700_000_005_000L) }, outcome,
            List(t"/out/a.jar", t"/out/b.jar"), List(t"kind:bench", t"N=4"), suites.map(_.suite),
            suites, Unset )

      val tinySuite: RunRecord.Suite =
        RunRecord.Suite
          ( t"fume.Tiny", true, at(1_700_000_001_000L), at(1_700_000_002_000L),
            RunRecord.Totals(2, 0, 0, 0), Runs.eventsFile(1), false )

      def noted(record: RunRecord): Text =
        Inline.plain(fume.Dashboard.note(record, t"just now", t"laptop"))

      test(m"a run in the list is noted by when it started, how it went and what launched it"):
        val totals = RunRecord.Totals(1210, 0, 4, 0)
        noted(record(t"a", Nil, t"passed").copy(totals = totals))

      . assert(_ == t"just now · 1,214 passed ·  Claude")

      // The icon is in the page itself: an `<img>` would be asked of the dashboard, at a path
      // it does not answer.
      test(m"an agent's icon is drawn inline in a run's note, for each agent which has one"):
        List(RunRecord.claude, RunRecord.codex, RunRecord.mcp).map: invoker =>
          val note: List[Inline] =
            fume.Dashboard.note(record(t"a", Nil, t"passed").copy(invoker = invoker), t"now", t"h")

          val page: Text = pyrocosm.HtmlRenderer().block(Block.Paragraph(note)).show
          page.contains(t"""<span class="pyro-glyph"><svg""") && !page.contains(t"<img")

      . assert(_ == List(true, true, true))

      test(m"a run's note counts its failures, and says nothing of a human or of this machine"):
        val totals = RunRecord.Totals(210, 3, 0, 1)
        noted(record(t"a", Nil, t"failed").copy(totals = totals, invoker = RunRecord.human))

      . assert(_ == t"just now · 4 of 214 failed")

      test(m"a run in flight, another fume's run and a run elsewhere are noted as such"):
        val running = record(t"a", Nil, Unset).copy(invoker = RunRecord.human, machine = t"desk")
        val sent = record(t"a", Nil, t"aborted").copy(invoker = RunRecord.remote, client = t"desk")
        (noted(running), noted(sent))

      . assert(_ == (t"just now · running · on desk", t"just now · aborted · for desk"))

      test(m"a run of a program's suites is noted with the platform it ran on"):
        val totals = RunRecord.Totals(38, 0, 0, 0)
        val native = record(t"a", Nil, t"passed").copy(totals = totals, platform = t"native")
        val other = native.copy(platform = t"esp32", invoker = RunRecord.human)
        (noted(native), noted(other))

      . assert: notes =>
          notes == (t"just now · 38 passed ·  Claude · on Scala Native", t"just now · 38 passed · on esp32")

      test(m"a record keeps its platform, and one written before there were any has none"):
        val plain: RunRecord = record(t"a", Nil, t"passed")
        val written: Text = RunRecord.write(plain)

        ( written.contains(t"platform"), RunRecord.read(written).let(_.platform),
          RunRecord.read(RunRecord.write(plain.copy(platform = t"wasi"))).let(_.platform) )

      . assert(_ == (false, Unset, t"wasi"))

      test(m"Fume has words in every language Pyrocosm's interface is in, English by default"):
        def said(tongue: Optional[Text]): Text =
          given Locale[pyrocosm.Tongue.Chrome] =
            pyrocosm.Tongue.locale(tongue.lay(Nil: List[Text])(List(_)))

          Phrases.noRuns()

        (said(t"fr-CA"), said(t"ko"), said(t"nl"), said(Unset))

      . assert:
          _ ==
            ( t"Aucune exécution pour l'instant.", t"아직 실행이 없습니다.", t"No runs yet.",
              t"No runs yet." )

      test(m"a run's note is said in its reader's language, the names in it as they are"):
        val japanese: Locale[pyrocosm.Tongue.Chrome] = pyrocosm.Tongue.locale(List(t"ja"))
        val totals = RunRecord.Totals(210, 3, 0, 1)
        val failed = record(t"a", Nil, t"failed").copy(totals = totals, invoker = RunRecord.human)
        val sent = record(t"a", Nil, t"aborted").copy(invoker = RunRecord.remote, client = t"desk")
        val away = record(t"a", Nil, Unset).copy(invoker = RunRecord.human, machine = t"desk")

        List(failed, sent, away).map: (run: RunRecord) =>
          Inline.plain(fume.Dashboard.note(run, t"たった今", t"laptop", japanese))

      . assert:
          _ ==
            List
              ( t"たった今 · 214 件中 4 件失敗", t"たった今 · 中断 · desk の依頼",
                t"たった今 · 実行中 · desk 上" )

      test(m"a finished run's totals are a sentence of the reader's language about two numerals"):
        def numerals(parts: List[Inline]): List[Double] = parts.bind:
          case Inline.Numeral(value, _) => List(value)
          case _                        => Nil

        val english: List[Inline] = fume.Dashboard.tally(12, 3)
        val korean: List[Inline] = fume.Dashboard.tally(12, 3, pyrocosm.Tongue.locale(List(t"ko")))
        val polish: List[Inline] = fume.Dashboard.tally(12, 3, pyrocosm.Tongue.locale(List(t"pl")))

        ( numerals(english), numerals(korean), numerals(polish),
          english.exists(_ == Inline.Textual(t" passed, ")),
          korean.exists(_ == Inline.Textual(t"개 통과, ")),
          polish.exists(_ == Inline.Textual(t"zaliczono: ")) )

      . assert(_ == (List(12.0, 3.0), List(12.0, 3.0), List(12.0, 3.0), true, true, true))

      test(m"a dashboard built for a Korean reader says Fume's words in Korean"):
        def words(dashboard: fume.Dashboard): List[Text] =
          dashboard.interface.panels.bind: (panel: pyrocosm.Panel) =>
            panel.title.lay(Nil: List[Text]) { title => List(Inline.plain(title)) }

        val korean: fume.Dashboard = fume.Dashboard(pyrocosm.Tongue.locale(List(t"ko")))
        val plain: fume.Dashboard = fume.Dashboard()

        ( words(korean), words(plain), korean.runs() == Sequence(Block.paragraph(t"아직 실행이 없습니다.")),
          korean.content() == Sequence(Block.paragraph(t"실행을 선택하세요.")),
          plain.runs() == Sequence(Block.paragraph(t"No runs yet.")) )

      . assert(_ == (List(t"실행"), List(t"Runs"), true, true, true))

      test(m"a run in the list has one mark and its name, as it is, whichever run is selected"):
        val run = record(t"a", Nil, t"passed")

        def marks(title: List[Inline]): Int = title.count:
          case Inline.Toned(_, List(Inline.Symbol(_))) => true
          case _                                       => false

        val toned: Boolean = fume.Dashboard.title(run).exists:
          case Inline.Toned(_, List(Inline.Strong(_))) => true
          case _                                       => false

        val plain: List[Inline] = fume.Dashboard.title(run)
        (marks(plain), toned, Inline.plain(plain).contains(t"project"))

      . assert(_ == (1, false, true))

      test(m"a record round-trips through TEL"):
        val original: RunRecord = record(t"20231114-222000-abcd", List(tinySuite), t"passed")
        RunRecord.read(RunRecord.write(original))

      . assert(_ == record(t"20231114-222000-abcd", List(tinySuite), t"passed"))

      test(m"an unfinished record round-trips with its absent fields absent"):
        val original: RunRecord = record(t"20231114-222001-abcd", Nil, Unset)

        RunRecord.read(RunRecord.write(original)).let: read =>
          (read.finished, read.outcome, read.running)

      . assert(_ == (Unset, Unset, true))

      test(m"records are written to the runs directory and loaded newest first"):
        Runs.write(record(t"20231114-222002-aaaa", Nil, t"failed"))
        Runs.write(record(t"20231114-222003-bbbb", Nil, t"passed"))
        val ids: List[Text] = Runs.load(100).map(_.id)

        ( ids.has(t"20231114-222002-aaaa"),
          ids.has(t"20231114-222003-bbbb"),
          ids.filter(_.starts(t"20231114-22200")) )

      . assert(_ == (true, true, List(t"20231114-222003-bbbb", t"20231114-222002-aaaa")))

      test(m"pruning keeps the newest runs and deletes the rest"):
        Runs.write(record(t"20231114-222004-cccc", Nil, t"passed"))
        val before: Int = Runs.ids.size
        Runs.prune(before - 1)
        (Runs.ids.size == before - 1, Runs.read(t"20231114-222002-aaaa").present)

      . assert(_ == (true, false))

      test(m"frames teed into a run directory are read back byte for byte"):
        val id: Text = t"20231114-222005-dddd"
        Runs.write(record(id, Nil, t"passed"))
        val frames: List[Data] = List(t"first".in[Data], t"second frame".in[Data], t"".in[Data])
        val writer: Optional[Runs.Writer] = Runs.writer(id, 1)
        val sink: EventStream.Sink = Runs.tee(writer, EventStream.Sink.forwarding { _ => () })
        sink.fingerprint(frames.head.or(t"".in[Data]))
        frames.skip(1).each(sink.frame)
        writer.let(_.close())

        def texts(chain: Chain[Data], done: List[Text]): List[Text] = chain match
          case head #:: tail => texts(tail, head.read[Text] :: done)
          case _             => done.reverse

        Runs.bytes(id, Runs.eventsFile(1)).let: data =>
          val chunks: Chain[Data] = Chain(data)
          texts(pyrocosm.Frames.split(chunks), Nil)

      . assert(_ == List(t"first", t"second frame", t""))

      // The frames a suite streams, by running it in this JVM through Probably's own streamer.
      def stream(fail: Boolean): List[Data] =
        if fail then java.lang.System.setProperty("fume.tiny.fail", "1")
        val output = java.io.ByteArrayOutputStream()

        try probably.Streamer.stream(t"fume.Tiny", t"", output)
        finally java.lang.System.clearProperty("fume.tiny.fail")

        val raw: scala.Array[Byte] = output.toByteArray.nn
        val chunks: Chain[Data] = Chain(Array.unsafeFrozen[Byte](raw))
        pyrocosm.Frames.split(chunks).to[List]

      def persisted(id: Text, frames: List[Data]): RunRecord =
        val stored: RunRecord = record(id, List(tinySuite), t"passed")
        Runs.write(stored)
        val writer: Optional[Runs.Writer] = Runs.writer(id, 1)

        // By recursion, not `each`, whose lambda would take a frame as an array which may be
        // read (`Array[Byte]^{any.rd}`), which is not the pure `Data` a writer's `frame` takes.
        def write(frames: List[Data]): Unit = frames match
          case frame :: more =>
            writer.let(_.frame(frame))
            write(more)

          case _ =>
            ()

        write(frames)
        writer.let(_.close())
        stored

      test(m"a run's results are replayed from its stored frames"):
        val stored: RunRecord = persisted(t"20231114-222006-eeee", stream(false))
        val replayed: Runs.Replayed = Runs.replay(stored)
        val totals: Doc.Totals = Documenting.totals(replayed.state)
        (replayed.availability, totals.passed, totals.failed)

      . assert(_ == (t"available", 2, 0))

      test(m"a failure replays with its diagnostics, and its rerun command"):
        val stored: RunRecord = persisted(t"20231114-222007-ffff", stream(true))
        val run: Journal.Run = Journal.Run(stored, Unset)
        val failures: Api.Failures = Views.failures(run, Runs.replay(stored).state)

        def summarize(failure: Api.Failure): (Text, Text, Boolean) =
          val id: Text = failure.ref.id
          val expected: Text = t"fume run -c /out/a.jar:/out/b.jar -s fume.Tiny $id"
          (failure.ref.name, failure.status, failure.rerun == expected && id.length == 6)

        failures.failures.map(summarize)

      . assert(_ == List((t"fails on demand", t"fail", true)))

      test(m"a failure in a program's suite is rerun from the program"):
        val stored: RunRecord =
          persisted(t"20231114-222008-abab", stream(true)).copy
            ( classpath = List(t"node", t"out/suites.js"), platform = t"js" )

        val run: Journal.Run = Journal.Run(stored, Unset)

        Views.failures(run, Runs.replay(stored).state).failures.map: failure =>
          failure.rerun.sub(failure.ref.id, t"<id>")

      . assert: reruns =>
          reruns == List(t"fume run --program 'node out/suites.js' --platform js -s fume.Tiny <id>")

      test(m"frames of another event schema are reported incompatible"):
        val bogus: List[Data] = List(t"not a fingerprint".in[Data])
        val stored: RunRecord = persisted(t"20231114-222008-0000", bogus)
        Runs.replay(stored).availability

      . assert(_ == t"incompatible")

      test(m"the API's totals encode as flat JSON"):
        Api.Totals(1, 2, 3, 4).in[Json].show

      . assert(_ == t"""{"passed":1,"failed":2,"aspirePassed":3,"aspireFailed":4}""")

      test(m"an absent optional field is omitted, and an instant is ISO 8601 in UTC"):
        Api.Daemon(7L, t"0.8.0", at(0L), t"/runs").in[Json].show

      . assert:
          _ == t"""{"pid":7,"version":"0.8.0","started":"1970-01-01T00:00:00Z",""" +
            t""""runsDirectory":"/runs"}"""

      test(m"a test ref without a moniker has no moniker key"):
        Api.TestRef
          ( t"abc123", t"a test", Unset, List(t"suite", t"a test"), t"a.Suite", t"a.scala", 9 )

        . in[Json].show

      . assert:
          _ == t"""{"id":"abc123","name":"a test","path":["suite","a test"],"suite":"a.Suite",""" +
            t""""file":"a.scala","line":9}"""

      test(m"the schema describes every type, with its memos"):
        dynamically[Json]:
          val schema: Json = Api.schema(t"0.8.0").in[Json]
          val names: List[Text] = schema.properties.as[Map[Text, Json]].keys.to[List]
          (names.size, schema.properties.Totals.properties.passed.description.as[Text])

      . assert(_ == (31, t"tests which passed, including measurements which completed"))

      // What every Pyrocosm daemon's tools answer with is described beside Fume's own types.
      test(m"the schema describes the types of the tools every daemon answers"):
        dynamically[Json]:
          val schema: Json = Api.schema(t"0.8.0").in[Json]
          val names: Set[Text] = schema.properties.as[Map[Text, Json]].keys.to[Set]
          val wanted: List[Text] =
            List(t"Job", t"PyrocosmDaemon", t"PyrocosmService", t"Daemon", t"Service")

          wanted.all(names.has(_))

      . assert(_ == true)

      test(m"the documentation carries the schema the server serves"):
        import formatting.indentedJsonFormatting
        val documented: Text = McpServer.documentation
        val opening: Text = t"```json\n"
        val start: Int = documented.s.lastIndexOf(opening.s) + opening.length
        val end: Int = documented.s.lastIndexOf("\n```")
        documented.s.substring(start, end).nn.tt == Api.schema(t"0.8.0").in[Json].show

      . assert(_ == true)

      // An MCP request to the server, as a client would POST it, answered in-process.
      def rpc(method: Text, params: Text): Json =
        McpServer.register(Answering)
        val body: Text = t"""{"jsonrpc":"2.0","id":1,"method":"$method","params":$params}"""
        val headers: List[Http.Header] = List(Http.Header(t"content-type", t"application/json"))

        // A spring's pull takes the tactic a truncated source raises through, so it is a
        // method rather than a lambda (Soundness 0.75.0).
        val spring: Stream.Source[Data] = new Stream.Source[Data]:
          def apply()(using Tactic[Truncation.Error]): (Stream[Data] over Credit)^ =
            Http.Body.Fixed(body.in[Data]).stream

        val request: Http.Request =
          Http.Request(Http.Post, 1.1, t"localhost".as[Host], t"/mcp", headers, spring)

        // Answered on threads which are ended before the response is returned.
        val response: Optional[Http.Response] =
          scala.caps.unsafe.unsafeDiscardUses(supervise(McpServer.service.respond(request)))

        def text(response: Http.Response): Text = response.body match
          case Http.Body.Fixed(data)     => data.read[Text]
          case Http.Body.Flowing(source) => source().memoize.read[Text]
          case _                         => t"{}"

        val answer: Text = response match
          case response: Http.Response => text(response)
          case _                       => t"{}"

        answer.read[Json]

      test(m"the server lists its tools"):
        dynamically[Json]:
          val tools: List[Json] = rpc(t"tools/list", t"{}").result.tools.as[List[Json]]
          tools.map(_.name.as[Text]).to[Set]

      . assert:
          _ == Set(t"runs", t"runsIn", t"run", t"results", t"suiteResults", t"failures", t"test",
                   t"benchmarks", t"captured", t"processes", t"suites", t"tests", t"launch",
                   t"cancel", t"daemon", t"jobs", t"job")

      test(m"every tool parameter is required, and documented"):
        dynamically[Json]:
          val tools: List[Json] = rpc(t"tools/list", t"{}").result.tools.as[List[Json]]

          tools.map: tool =>
            val properties: Int = tool.inputSchema.properties.as[Map[Text, Json]].size
            val required: Int = tool.inputSchema.required.as[List[Text]].size
            (properties == required, tool.description.as[Text].length > 20)

          . distinct

      . assert(_ == List((true, true)))

      test(m"the server answers `processes` with this daemon"):
        dynamically[Json]:
          val result: Json = rpc(t"tools/call", t"""{"name":"processes","arguments":{}}""").result
          result.structuredContent.result.daemon.pid.as[Long] == ProcessHandle.current.nn.pid

      . assert(_ == true)

      test(m"the server answers `run` for a persisted run"):
        dynamically[Json]:
          val call: Text = t"""{"name":"run","arguments":{"id":"20231114-222006-eeee"}}"""
          val result: Json = rpc(t"tools/call", call).result
          val detail: Json = result.structuredContent.result

          ( detail.summary.invoker.as[Text],
            detail.results.as[Text],
            detail.suites.as[List[Json]].size )

      . assert(_ == (t"claude", t"available", 1))

      test(m"the server serves the schema resource"):
        dynamically[Json]:
          val result: Json = rpc(t"resources/read", t"""{"uri":"fume://schema"}""").result
          result.contents.as[List[Json]].head.let(_.text.as[Text].starts(t"{"))

      . assert(_ == true)

      // A tool's failure is `Api.Error`, whose message the agent reads after its code's label.
      test(m"the server answers an unknown run with the error's code"):
        dynamically[Json]:
          val call: Text = t"""{"name":"run","arguments":{"id":"20000101-000000-none"}}"""
          val result: Json = rpc(t"tools/call", call).result
          val text: Optional[Text] = result.content.as[List[Json]].head.let(_.text.as[Text])
          (result.isError.as[Boolean], text.let(_.starts(t"↯/f.29.1.2 no run is known")))

      . assert(_ == (true, true))

      // A run's name names it wherever its id does.
      test(m"the server answers `run` for a run's name, and with it"):
        val id: Text = start(List(t"n.Tests"))
        Journal.finish(id, Journal.Outcome.Passed, Unset)
        val name: Text = Journal.name(id).or(t"")

        dynamically[Json]:
          val call: Text = t"""{"name":"run","arguments":{"id":"$name"}}"""
          val result: Json = rpc(t"tools/call", call).result
          val summary: Json = result.structuredContent.result.summary
          (name != t"", summary.id.as[Text] == id, summary.name.as[Text] == name)

      . assert(_ == (true, true, true))

    suite(m"Names"):
      def record(id: Text, name: Optional[Text]): RunRecord =
        RunRecord
          ( id, t"0.8.0", t"/work/project", t"human", t"123", t"laptop", at(1_700_000_000_000L),
            at(1_700_000_005_000L), t"passed", List(t"/out/a.jar"), Nil, Nil, Nil, Unset, Unset,
            name )

      val words: List[Text] = List(t"ant", t"bee", t"cat", t"dog", t"eel")

      // Another process which is alive, to hold a name as another tool's daemon would.
      val other: Long =
        val parent: java.util.Optional[java.lang.ProcessHandle] =
          java.lang.ProcessHandle.current.nn.parent.nn

        if parent.isPresent then parent.get.nn.pid else java.lang.ProcessHandle.current.nn.pid

      val alone: Boolean = other == java.lang.ProcessHandle.current.nn.pid
      val moment: Long = java.lang.System.currentTimeMillis

      test(m"a run is issued a name as it begins, which its record keeps and fume holds"):
        val id: Text = start(List(t"k.Tests"))
        val name: Optional[Text] = Journal.name(id)
        val kept: Optional[Text] = Runs.read(id).let(_.name)

        val holder: Optional[Text] =
          pyrocosm.Names.shared.held.seek { entry => name.lay(false)(_ == entry.name) }.let(_.tool)

        Journal.finish(id, Journal.Outcome.Passed, Unset)
        (name.present, kept == name, holder, Journal.name(id) == name)

      . assert(_ == (true, true, t"fume", true))

      test(m"no two runs are issued one name"):
        val ids: List[Text] = List(start(List(t"l.Tests")), start(List(t"l.Tests")))
        val names: List[Optional[Text]] = ids.map(Journal.name(_))
        ids.each(Journal.finish(_, Journal.Outcome.Passed, Unset))
        (names.all(_.present), names.distinct.size)

      . assert(_ == (true, 2))

      test(m"a run is found by its name, as by its id"):
        val id: Text = start(List(t"m.Tests"))
        val name: Text = Journal.name(id).or(t"")
        val during: Optional[Text] = Journal.find(name).let(_.id)
        Journal.finish(id, Journal.Outcome.Passed, Unset)
        (during == id, Journal.find(name).let(_.id) == id, Journal.find(id).let(_.name) == name)

      . assert(_ == (true, true, true))

      test(m"every run which is listed holds its name, and one listed no longer gives it back"):
        val first: Text = start(List(t"o.Tests"))
        val name: Optional[Text] = Journal.name(first)
        Journal.finish(first, Journal.Outcome.Passed, Unset)

        var count: Int = 0

        while count < Journal.history - 1 do
          Journal.finish(start(List(t"o.Tests")), Journal.Outcome.Passed, Unset)
          count += 1

        val last: Optional[Boolean] = Journal.completed.seek(_.id == first).let(_.held)
        Journal.finish(start(List(t"o.Tests")), Journal.Outcome.Passed, Unset)
        val listed: Boolean = Journal.completed.exists(_.id == first)
        def named(entry: pyrocosm.Names.Entry): Boolean = name.lay(false)(_ == entry.name)
        val free: Boolean = !pyrocosm.Names.shared.held.exists(named(_))

        (last, listed, free, Journal.completed.count(_.held))

      . assert(_ == (true, false, true, 64))

      test(m"a record written before runs had names is read, and has none"):
        val written: Text = RunRecord.write(record(t"20231114-222100-abcd", Unset))
        val lines: List[Text] = written.cut(t"\n")
        (lines.exists(_.starts(t"name")), RunRecord.read(written).let(_.name))

      . assert(_ == (false, Unset))

      test(m"a record keeps its run's name"):
        val written: Text = RunRecord.write(record(t"20231114-222101-abcd", t"otter"))
        RunRecord.read(written).let(_.name)

      . assert(_ == t"otter")

      test(m"a run with a name is called it in the list, and says where it is from beneath"):
        val named: RunRecord = record(t"20231114-222102-abcd", t"otter")
        val plain: RunRecord = record(t"20231114-222103-abcd", Unset)

        def faint(title: List[Inline]): Boolean = title.exists:
          case Inline.Toned(pyrocosm.Tone.Muted, _) => true
          case _                                    => false

        def note(record: RunRecord): Text =
          Inline.plain(fume.Dashboard.note(record, t"just now", t"laptop"))

        ( Inline.plain(fume.Dashboard.title(named)), faint(fume.Dashboard.title(named)),
          Inline.plain(fume.Dashboard.title(named, false)),
          faint(fume.Dashboard.title(named, false)), note(named).starts(t"project · just now"),
          Inline.plain(fume.Dashboard.title(plain)).ends(t"project"),
          note(plain).starts(t"just now") )

      . assert: result =>
          result(0).ends(t" otter") && !result(1) && result(2).ends(t" otter") && result(3) &&
            result(4) && result(5) && result(6)

      test(m"a run is titled by its name and where it is from, as its job is"):
        ( record(t"20231114-222104-abcd", t"otter").label,
          record(t"20231114-222104-abcd", Unset).label,
          record(t"20231114-222104-abcd", t"otter").copy(workspace = t"").label,
          record(t"20231114-222104-abcd", Unset).copy(workspace = t"").label )

      . assert(_ == (t"otter · project", t"project", t"otter", t"run 20231114-222104-abcd"))

      test(m"a summary of a run has its name"):
        val named: RunRecord = record(t"20231114-222105-abcd", t"otter")
        val plain: RunRecord = record(t"20231114-222106-abcd", Unset)

        ( Views.summary(Journal.Run(named, Unset, true)).name,
          Views.summary(Journal.Run(plain, Unset)).name )

      . assert(_ == (t"otter", Unset))

      // A daemon which loads its history takes the names of its newest runs again; a name
      // something else was issued meanwhile is that run's no longer.
      test(m"the newest runs of a loaded history hold their names again, but for one taken"):
        val directory: Optional[Path on Linux] = scratch()
        val names: pyrocosm.Names = pyrocosm.Names(directory, words)
        val beside: pyrocosm.Names = pyrocosm.Names(directory, words, other, moment)
        val taken: Boolean = alone || beside.claim(t"bee", t"flame")

        val records: List[RunRecord] =
          List
            ( record(t"20231114-222115-abcd", t"ant"), record(t"20231114-222114-abcd", t"bee"),
              record(t"20231114-222113-abcd", Unset), record(t"20231114-222112-abcd", t"cat"),
              record(t"20231114-222111-abcd", t"ant"), record(t"20231114-222110-abcd", t"dog") )

        val runs: List[Journal.Run] = Journal.adopt(records, names, 5)
        val held: List[Text] = names.held.filter(_.tool == t"fume").map(_.name)
        val settled: List[Journal.Run] = Journal.settle(runs, names, 1)

        ( taken, runs.map(_.held), runs.map(_.record.name), held.has(t"ant") && held.has(t"cat"),
          held.size, settled.map(_.held), settled.map(_.record.name) == runs.map(_.record.name),
          names.held.filter(_.tool == t"fume").map(_.name) )

      . assert: result =>
          val bee: Optional[Text] = if alone then t"bee" else Unset

          result ==
            ( true, List(true, alone, false, true, false, false),
              List[Optional[Text]](t"ant", bee, Unset, t"cat", t"ant", t"dog"), true,
              if alone then 3 else 2, List(true, false, false, false, false, false), true,
              List(t"ant") )

      // Last of the journal's tests, since it deletes the runs the others made.
      test(m"a run pruned from the runs directory is listed no longer, and gives its name back"):
        val old: Text = start(List(t"p.Tests"))
        val name: Text = Journal.name(old).or(t"")
        Journal.finish(old, Journal.Outcome.Passed, Unset)
        // Ids sort by the second their runs began in, and these two must sort as they began.
        Thread.sleep(1100L)
        val young: Text = start(List(t"p.Tests"))
        Journal.finish(young, Journal.Outcome.Passed, Unset)
        val before: Boolean = pyrocosm.Names.shared.held.exists(_.name == name)
        Journal.prune(Runs.ids.count(_.s.compareTo(old.s) > 0))
        val after: Boolean = pyrocosm.Names.shared.held.exists(_.name == name)

        ( before, after, Journal.completed.exists(_.id == old),
          Journal.completed.exists(_.id == young), Journal.find(name).absent )

      . assert(_ == (true, false, false, true, true))

    suite(m"Exit statuses"):
      test(m"every status of Fume's own is in 32–99, and no two are the same"):
        pyrocosm.Harness.statuses(List(NoSuites, RunTimedOut, NoCoverage))

      . assert(_ == Nil)

    suite(m"Bolt codes"):
      import errorDiagnostics.emptyDiagnostics

      test(m"an API error is coded by its reason"):
        Api.Error(Api.Error.Reason.UnknownSuite(t"a.Suite", t"last")).bolt.text

      . assert(_ == t"↯/f.29.1.4")

      test(m"an API error's message follows its code's label"):
        Api.Error(Api.Error.Reason.NoEntries).getMessage.nn.tt

      . assert(_ == t"↯/f.29.1.3 the classpath names no entries")

      test(m"a connection which could not be made carries Pyrocosm's code for the reason"):
        val reason: pyrocosm.Peer.Error.Reason = pyrocosm.Peer.Error.Reason.Unreachable(t"far")
        FumeBolts(FumeBolts.connection).carrying(pyrocosm.Peer.Error(reason).bolt).text

      . assert(_ == t"↯/f.31.8/f.8.1.3")

      test(m"a failure is announced after its code's label"):
        given Environment = name => if name == t"CLAUDECODE" then t"1" else Unset
        val buffer: java.io.ByteArrayOutputStream = java.io.ByteArrayOutputStream()
        val stream: java.io.PrintStream = java.io.PrintStream(buffer, true, "UTF-8")
        given Stdio = Stdio(null, stream, null, termcapDefinitions.basicTermcap)
        val message: Text = t"no test suites were found on the classpath"
        Narration.announce(message, FumeBolts(FumeBolts.noSuites))
        buffer.toString("UTF-8").nn.tt.trim

      . assert(_ == t"↯/f.31.3 no test suites were found on the classpath")

      test(m"a message with no code is announced as it is"):
        given Environment = name => if name == t"CLAUDECODE" then t"1" else Unset
        val buffer: java.io.ByteArrayOutputStream = java.io.ByteArrayOutputStream()
        val stream: java.io.PrintStream = java.io.PrintStream(buffer, true, "UTF-8")
        given Stdio = Stdio(null, stream, null, termcapDefinitions.basicTermcap)
        Narration.announce(t"running a.Suite")
        buffer.toString("UTF-8").nn.tt.trim

      . assert(_ == t"running a.Suite")

      test(m"what a command was asked for is concluded on standard output"):
        given Environment = name => if name == t"CLAUDECODE" then t"1" else Unset
        val buffer: java.io.ByteArrayOutputStream = java.io.ByteArrayOutputStream()
        val stream: java.io.PrintStream = java.io.PrintStream(buffer, true, "UTF-8")
        given Stdio = Stdio(stream, null, null, termcapDefinitions.basicTermcap)
        Narration.conclude(t"2 of 2 suites passed")
        Narration.announce(t"running a.Suite")
        buffer.toString("UTF-8").nn.tt.trim

      . assert(_ == t"2 of 2 suites passed")
