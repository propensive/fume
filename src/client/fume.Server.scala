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

import soundness.*

import dysasymptotics.linearSize
import pyrocosm.Machine
import pyrocosm.WebService
import pyrocosm.{Action, Activity, Audience, Block, Event, Hints, Inline, Interface, Panel, Tone}
import pyrocosm.{Tool, hints}

// The runs the daemon has seen, for the web front-end: the board of every suite in flight,
// and the final blocks of every suite that has finished, kept for the runs the journal
// remembers. A run registers its board when serving is on, so a browser opened before or
// during a run watches the same cells the terminal shows.
object Server:
  // A finished suite's report. Its board is kept with it when a test of it can be turned, so
  // that the report can be laid out again; `extra` is what follows the board's own blocks.
  // `version` counts the layouts it has had, which is how a dashboard knows to show it again.
  final class Finished
    ( val suite: Text, blocks0: List[Block], board: Optional[fume.Board], extra: List[Block] ):

    @scala.caps.unsafe.untrackedCaptures
    @volatile
    private var current: List[Block] = blocks0

    @scala.caps.unsafe.untrackedCaptures
    @volatile
    private var version0: Int = 0

    def blocks: List[Block] = current
    def version: Int = version0

    // Turns the test `action` is the button of, if it is one of this report's.
    def turn(action: Action): Boolean = board.lay(false): board =>
      synchronized:
        if !board.turn(action) then false else
          current = board.report(extra)
          version0 += 1
          true

  private val serving0: Atomic[Boolean] = Atomic(false)

  // The services this daemon is serving, by name — `dashboard`, `listener`, `mcp` — and port,
  // for the MCP server's `processes`.
  private val services0: Registry.Shared[Text, Int] = Registry.Shared()

  // Both registries are amended by the runs' threads and read by the dashboard's, so every
  // access is mutex-guarded, as the journal's are: each is written in place, and the mutex is
  // what makes two of them change together.
  private val mutex: Mutex = Mutex()

  private val boards: Registry.Shared[Text, fume.Board] = Registry.Shared()

  // A run's finished suites, the newest first: `done` gives them in the order they finished.
  private val finished: Registry.Shared[Text, List[Finished]] = Registry.Shared()

  // Every run in flight registers its model, whether or not anyone is watching a board, so
  // the MCP server can answer for it live; and the pid of the JVM a forked suite runs in.
  private val models: Registry.Shared[Text, Model] = Registry.Shared()
  private val forks: Registry.Shared[Text, Long] = Registry.Shared()

  def serving: Boolean = serving0()
  def serving_=(value: Boolean): Unit = serving0() = value

  def announce(service: Text, port: Int): Unit = mutex:
    services0(_.put(service, port))

  def withdraw(service: Text): Unit = mutex { services0(_.discard(service)) }
  def services: List[(Text, Int)] = mutex(services0(_.snapshot())).to[List]

  def attach(run: Text, board: fume.Board): Unit = mutex { boards(_.put(run, board)) }

  // A suite of the run has finished: its board's last report is kept for the dashboard, and
  // the board with it if the report has anything to turn.
  def detach(run: Text, suite: Text, board: fume.Board, extra: List[Block]): Unit =
    val kept: Optional[fume.Board] = if board.turnable then board else Unset
    finish(run, Finished(suite, board.report(extra), kept, extra))

  // A suite finished with nobody serving a dashboard to show its report on.
  def forgo(run: Text, suite: Text): Unit = finish(run, Finished(suite, Nil, Unset, Nil))

  private def finish(run: Text, report: Finished): Unit = mutex:
    boards(_.discard(run))
    finished { reports => reports(run) = report :: reports.probe(run, Unset).or(Nil) }

  // A press of a test's turning button in a run's report: the test is turned, and the report
  // — the board's next paint while the run is in flight, a finished suite's blocks after —
  // laid out again. False if the action is not such a button's.
  def turn(run: Text, action: Action): Boolean =
    val live: Boolean = board(run).lay(false): board =>
      if !board.turn(action) then false else
        board.refresh(force = true)
        true

    live || done(run).exists(_.turn(action))

  def board(run: Text): Optional[fume.Board] = mutex(boards(_.probe(run, Unset)))
  def done(run: Text): List[Finished] = mutex(finished(_.probe(run, Unset))).or(Nil).reverse

  def open(run: Text, model: Model): Unit = mutex { models(_.put(run, model)) }
  def close(run: Text): Unit = mutex { models(_.discard(run)); forks(_.discard(run)) }
  def model(run: Text): Optional[Model] = mutex(models(_.probe(run, Unset)))

  def fork(run: Text, pid: Long): Unit = mutex { forks(_.put(run, pid)) }
  def unfork(run: Text): Unit = mutex { forks(_.discard(run)) }
  def forked(run: Text): Optional[Long] = mutex(forks(_.probe(run, Unset)))

  def forget(run: Text): Unit = mutex:
    boards(_.discard(run))
    finished(_.discard(run))

// The dashboard as the web front-end `Tool` serves from the daemon: launched once, for as long
// as the daemon lives, when a config says `serve`, and stopped by `fume quit`. It is served
// behind the machine's Pyrocosm hub, at `/fume/` on the hub's origin (8090), from a port of its
// own the hub reaches it by; a `port` in a config serves it on that port too. `fume serve`
// remains the interactive way to serve it, from a terminal.
object Dashboard:
  // The host's zone, for a run's time of day. Aviation has no notion of a system default, so
  // the JVM is asked for its name; UTC if aviation does not know it.
  private lazy val timezone: Timezone =
    safely(Timezone(java.time.ZoneId.systemDefault.nn.getId.nn.tt)).or(tz"UTC")

  // Where the dashboard on `port` is found.
  def address(port: Int): Text = Fume.address(port)

  // A run in the list of runs: one mark, for how it stands — in flight, passed, failed, or
  // stopped short — and its name, which is its record's, with what else is worth knowing of
  // it in a note beneath, set smaller. The selected run's name is strong, and in the accent.
  def title(record: RunRecord, selected: Boolean): List[Inline] =
    val standing: Inline = record.outcome.lay(Inline.glyph(Tone.Accent, pyrocosm.Glyph.Running)):
      case RunRecord.passed => Inline.glyph(Tone.Success, pyrocosm.Glyph.Check)
      case RunRecord.failed => Inline.glyph(Tone.Failure, pyrocosm.Glyph.Cross)
      case _                => Inline.glyph(Tone.Warning, pyrocosm.Glyph.Warning)

    val name: Inline =
      if selected then Inline.Toned(Tone.Accent, List(Inline.Strong(Inline.text(record.name))))
      else Inline.Textual(record.name)

    List(standing, Inline.Textual(t" "), name)

  // The note beneath a run's name, its parts separated by a dot: `when` it started; how it
  // went — its tests' count, or how many of them failed, or, for a run with no totals, the
  // word for its outcome; who launched it, when that was not a human at a terminal — an
  // agent or an MCP client, with its icon, or the machine whose fume sent it here; and the
  // machine it ran on, when that is not `host`, this one. What a record holds besides — the
  // launching client's process id, the classpath, the selection — is the report's to show.
  // Fume's own words in it are said in the reader's language (`locale`).
  def note
    ( record: RunRecord,
      when:   Text,
      host:   Text,
      locale: Locale[Phrases.Spoken] = Phrases.english )
  :   List[Inline] =

    given Locale[Phrases.Spoken] = locale
    def count(number: Int): Text = Figures.grouped(number)

    val result: Text = record.totals.lay(outcome(record.outcome, locale)): totals =>
      val failed: Int = totals.failed + totals.aspireFailed

      if failed == 0 then Phrases.passedCount(count(totals.total))()
      else Phrases.failedOf(count(failed), count(totals.total))()

    val invoker: Invoker = Invoker.of(record.invoker)

    val launcher: List[List[Inline]] = invoker match
      case Invoker.Human  => Nil
      case Invoker.Remote => List(Inline.text(Phrases.forClient(record.client)()))
      case Invoker.Mcp    => List(agent(invoker, t"MCP"))
      case _              => List(agent(invoker, invoker.name))

    val machine: List[List[Inline]] =
      if record.machine == host || record.machine == t"" then Nil
      else List(Inline.text(Phrases.onMachine(record.machine)()))

    // Where a program's suites ran, if not on a JVM: `on Scala Native`, as a machine is named.
    val platform: List[List[Inline]] =
      record.platform.lay(Nil: List[List[Inline]]): platform =>
        List(Inline.text(Phrases.onMachine(RunRecord.platformName(platform))()))

    val rest: List[List[Inline]] = List(Inline.text(result)) + launcher + machine + platform
    Inline.text(when) + rest.bind: part => Inline.Textual(t" · ") :: part

  // The word for how a run stands: one of the outcomes a record knows, in the reader's
  // language, or whatever else a record says, as it says it; `running`, while it says nothing.
  def outcome(recorded: Optional[Text], locale: Locale[Phrases.Spoken] = Phrases.english): Text =
    given Locale[Phrases.Spoken] = locale

    recorded.lay(Phrases.running()):
      case RunRecord.passed => Phrases.passed()
      case RunRecord.failed => Phrases.failed()
      case t"aborted"       => Phrases.aborted()
      case other            => other

  // A finished run's totals, as a sentence of the reader's language around the two figures,
  // each of which is a numeral where it stands in the sentence.
  def tally(passed: Int, failed: Int, locale: Locale[Phrases.Spoken] = Phrases.english)
  :   List[Inline] =

    given Locale[Phrases.Spoken] = locale
    val first: Text = t"\u0001"
    val second: Text = t"\u0002"

    def numerals(text: Text, mark: Text, figure: Int)(rest: Text => List[Inline]): List[Inline] =
      text.cut(mark) match
        case List(before, after) =>
          rest(before) + List(Inline.Numeral(figure.toDouble, 0)) + rest(after)

        case _ =>
          rest(text)

    def plain(text: Text): List[Inline] = if text == t"" then Nil else List(Inline.Textual(text))

    numerals(Phrases.tally(first, second)(), first, passed): (part: Text) =>
      numerals(part, second, failed)(plain)

  // An agent or a protocol in a note: its icon, given as the SVG which draws it, for the
  // page to draw inline, and its name, which is all the icon would say, so it has no
  // description of its own.
  private def agent(invoker: Invoker, name: Text): List[Inline] =
    invoker.drawing.lay(Inline.text(name)): svg =>
      List(Inline.Icon(svg, t""), Inline.Textual(t" $name"))

  // Served until `stop`, as every tool's web front-end is (`WebService`): the dashboard is
  // rebuilt a few times a second by the ticker, for as long as the front-end runs, exactly as
  // the interactive `fume serve` loop rebuilds it. The MCP server answers `/mcp` on the
  // dashboard's port too, so one address serves both. A run asks whether a dashboard is being
  // served before it builds a board for one, and the daemon's services are told of it for as
  // long as it is, which is what the service's start and stop are heard for.
  //
  // Each tab's dashboard is built for whoever opened it, and says Fume's own words in the
  // first of their languages it has.
  val web: Tool.Web =
    WebService.attending
      ( fallback = Answering.fallback,
        started  = (port: Int) => { Server.serving = true; Server.announce(t"dashboard", port) },
        stopped  = () => { Server.serving = false; Server.withdraw(t"dashboard") } ):
      (audience: Audience) =>
        val dashboard =
          Dashboard(Phrases.locale(pyrocosm.Tongue.choose(audience.languages, Phrases.spoken)))

        WebService.Session(dashboard.interface, dashboard.handle, () => dashboard.refresh())

// The dashboard: the journal's runs to choose from, and the chosen run's report, live while it
// runs. Rebuilt from the journal and the registry a few times a second; each cell is assigned
// only when its content has changed, so a quiet dashboard sends nothing. Its own words — the
// list of runs, how each stands, when it started, the panels' empty states — are said in its
// reader's language (`locale`); a run's report is the board's, laid out once for every reader
// and for the terminal, and is not.
final class Dashboard(locale: Locale[Phrases.Spoken] = Phrases.english):
  private given Locale[Phrases.Spoken] = locale
  private val mutex: Mutex = Mutex()

  // The action selecting each run, by run id, made as the run first appears.
  private val actions: Registry.Shared[Text, Action] = Registry.Shared()

  @scala.caps.unsafe.untrackedCaptures
  @volatile
  private var selected: Optional[Text] = Unset

  @scala.caps.unsafe.untrackedCaptures
  private var lastRuns: Sequence[Block] = Sequence()

  @scala.caps.unsafe.untrackedCaptures
  private var lastLive: AnyRef | Null = null

  @scala.caps.unsafe.untrackedCaptures
  private var lastFinished: Int = -1

  @scala.caps.unsafe.untrackedCaptures
  private var lastLayouts: Int = 0

  @scala.caps.unsafe.untrackedCaptures
  private var lastRun: Optional[Text] = Unset

  @scala.caps.unsafe.untrackedCaptures
  private var lastActivities: List[Activity] = Nil

  val runs: pyrocosm.Live[Sequence[Block]] =
    pyrocosm.Live(Sequence(Block.paragraph(Phrases.noRuns())))

  val content: pyrocosm.Live[Sequence[Block]] =
    pyrocosm.Live(Sequence(Block.paragraph(Phrases.selectRun())))

  private def action(run: Text): Action = mutex:
    actions(_.establish(run)(Action(t"run-$run")))

  // A press is of a run in the list, which selects it, or of the button beside a test over
  // several axes in the report being shown, which turns that test in that run (`Rotations`).
  def handle(event: Event): Unit = event match
    case Event.Pressed(action) =>
      val known: List[(Text, Action)] = mutex(actions(_.snapshot())).to[List]
      val found: Optional[Text] = known.seek(_(1) == action).let(_(0))

      found.or(selected.let { run => if Server.turn(run, action) then run else Unset }).let: run =>
        selected = run
        refresh()

    case _ =>
      ()

  // When a run started: relative to now within the hour — "just now", "5 minutes ago" — and
  // as a time of day beyond it. The dashboard is rebuilt a few times a second, so a relative
  // time keeps current.
  private def when(started: Instant over Unix): Text =
    val minutes: Long = ((now() - started).value/60.0).toLong

    if minutes < 1L then Phrases.justNow()
    else if minutes == 1L then Phrases.minuteAgo()
    else if minutes < 60L then Phrases.minutesAgo(minutes.toString.tt)()
    else
      import calendars.gregorianCalendar
      import timeFormats.railwayTimeFormat
      (started in Dashboard.timezone).time.show

  // What a run is called: its record's name, which no suite starting or finishing changes.
  private def nameOf(run: Journal.Run): Text = run.record.name

  // A run in flight as an activity: its name, its board's gauge, with the board's caption and
  // verdict as its state, and the action selecting the run, so its card opens the run's view.
  // A run whose board is not yet attached is starting.
  private def activityOf(run: Journal.Run): Activity =
    val board: Optional[Activity] = Server.board(run.id).let(_.activity)
    val status: pyrocosm.Status = board.let(_.status).or(pyrocosm.Status.Reckoning(0L, Unset))

    val state: List[Inline] =
      board.lay(Inline.text(Phrases.starting())): activity =>
        activity.title + List(Inline.Textual(t" · ")) + activity.state

    val destination: Inline.Destination = Inline.Destination.Internal(action(run.id))
    Activity(run.id, Inline.text(nameOf(run)), status, destination, state)

  private def runItem(run: Journal.Run): Block.Item =
    val title: List[Inline] = Dashboard.title(run.record, selected == run.id)
    val host: Text = Machine.Identity.local.hostname
    val note: List[Inline] = Dashboard.note(run.record, when(run.record.started), host, locale)
    Block.Item(List(Block.Paragraph(title)), action(run.id), note = note)

  // Whether two references are the same object, or both absent: how a board's published blocks
  // are known to be unchanged without comparing them.
  private def identical(left: AnyRef | Null, right: AnyRef | Null): Boolean = (left, right) match
    case (left: AnyRef, right: AnyRef) => left eq right
    case _                             => left == null && right == null

  // Rebuild what has changed. Called by the serving loop a few times a second, and after a
  // selection.
  def refresh(): Unit = synchronized:
    val active = Journal.active
    val completed = Journal.completed

    if selected.absent then (active + completed).head.let: run => selected = run.id

    val items: List[Block.Item] = (active + completed).map(runItem)

    val listing: Sequence[Block] =
      if items.nil then Sequence(Block.paragraph(Phrases.noRuns()))
      else Sequence(Block.Listing(false, items))

    if listing != lastRuns then
      lastRuns = listing
      runs() = listing

    // Every run in flight is a card in the masthead, and gone once it finishes.
    val activities: List[Activity] = active.map(activityOf)

    if activities != lastActivities then
      lastActivities = activities
      interface.activities() = activities.to[Sequence]

    selected.let: run =>
      val board = Server.board(run)
      val finished = Server.done(run)

      val live: AnyRef | Null = board.lay(null: AnyRef | Null): board =>
        board.webResults() match
          case results: AnyRef => results
          case _               => null

      // How many layouts the finished suites have had between them: one more whenever a test
      // of one is turned, from this dashboard or another.
      val layouts: Int = finished.map(_.version).fold(0)(_ + _)

      val changed =
        lastRun != run || finished.size != lastFinished || layouts != lastLayouts ||
          !identical(live, lastLive)

      lastRun = run
      lastFinished = finished.size
      lastLayouts = layouts
      lastLive = live

      if changed then
        val past: List[Block] = finished.bind: entry =>
          Block.Heading(2, Inline.text(entry.suite)) :: entry.blocks

        val current: List[Block] = board.lay(Nil: List[Block]): board =>
          Block.Heading(2, Inline.text(board.title)) :: board.webResults().to[List]

        // A finished run's report opens with its outcome and totals; a run in flight has its
        // card in the masthead instead.
        val summary: List[Block] = if board.present then Nil else
          (active + completed).seek(_.id == run).lay(Nil: List[Block]): entry =>
            val running: Inline = Inline.Toned(Tone.Accent, Inline.text(Phrases.running()))

            val outcome: Inline = entry.record.outcome.lay(running):
              case RunRecord.passed => Inline.Toned(Tone.Success, Inline.text(Phrases.passed()))
              case RunRecord.failed => Inline.Toned(Tone.Failure, Inline.text(Phrases.failed()))
              case _                => Inline.Toned(Tone.Warning, Inline.text(Phrases.aborted()))

            val totals: List[Inline] = entry.record.totals.lay(Nil: List[Inline]): totals =>
              Inline.Textual(t"  ") :: Dashboard.tally(totals.passed, totals.failed, locale)

            List(Block.Paragraph(outcome :: totals))

        val all = summary + past + current
        content() =
          if all.nil then Sequence(Block.paragraph(Phrases.nothingRecorded()))
          else all.to[Sequence]

  val interface: Interface =
    Interface
      ( Inline.text(t"fume"),
        List
          ( Panel
              ( Panel.Id(t"runs"),
                Panel.Role.Navigation,
                Inline.text(Phrases.runs()),
                runs,
                Panel.Priority.Important ),
            Panel
              ( Panel.Id(t"run"),
                Panel.Role.Primary,
                Unset,
                content,
                Panel.Priority.Essential,
                hints = Hints(hints.Follow) ) ) )
