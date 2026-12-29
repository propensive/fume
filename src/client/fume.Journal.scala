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
import pyrocosm.{Activity, Inline, Job, Jobs, Names}

// The daemon's record of test runs: every `run` invocation is entered in the journal when it
// starts and moves to the completed list when it finishes. The journal lives in the DAEMON,
// which outlives each client, so it accumulates the history of every run the daemon has
// served — several may be in flight at once (one per client), so every operation is
// mutex-guarded and keyed by run id.
//
// Every run is a `RunRecord`, persisted under the runs directory (`Runs`) as it changes: the
// journal is a cache over that directory, loaded from it when the daemon first needs its
// history, so a run survives the daemon that made it, and ids are stable across daemons.
//
// Every run in flight is also a job in the daemon's registry of jobs (`Jobs.shared`), under
// the run's own id, from the moment it is entered here until it is completed: which is what
// shows it on the swarm, and to every other tool, whether or not a board or a dashboard is
// showing it, and what lets it be called off by its id. The registry holds no more of a run
// than its name, who asked for it, how far it has got and how it ended; the record is here.
//
// Every run has a name, an animal, which Pyrocosm issues it as it is entered here
// (`Names.shared`), so that nothing else on the machine, of fume's or another tool's, is called
// the same, and which its record keeps. The machine has some 250 animals for every tool, and
// the runs directory keeps 200 runs by default, so not every run fume remembers holds its name:
// the runs in flight and the newest completed ones do, `named` of them in all, and an older
// run's name is given back, and is from then on only what the run was called (`Run#held`). A
// run which leaves the history altogether (`prune`) gives its name back too. The names of the
// newest runs are taken again (`Names#claim`) when the history is loaded, since a name is its
// holder's only for as long as that daemon lives; one which something else has been issued
// meanwhile is not this run's any more, and the run is listed as a run with no name is.
//
// Named `Journal`, not `Ledger`: `Ledger` is a Soundness type (fume's own `Model` keys its
// entries with one), and a package-level `fume.Ledger` would shadow it throughout `fume`.
object Journal:
  // How a run ended. A run still in flight has no outcome.
  enum Outcome:
    case Passed, Failed, Aborted, TimedOut

    def show: Text = this match
      case Passed   => RunRecord.passed
      case Failed   => RunRecord.failed
      case Aborted  => RunRecord.aborted
      case TimedOut => RunRecord.timedOut

    // How the run's job ended, in the words every tool's jobs end in.
    def job: Job.Outcome = this match
      case Passed   => Job.Outcome.Succeeded
      case Failed   => Job.Outcome.Failed
      case Aborted  => Job.Outcome.Cancelled
      case TimedOut => Job.Outcome.TimedOut

  // A run as the journal holds it: its record, and — for a run in flight — the suite it is
  // executing, which is the daemon's knowledge alone and not persisted; and whether this
  // daemon holds the run's name, so that it is the name of nothing else.
  case class Run(record: RunRecord, current: Optional[Text], held: Boolean = false):
    def id: Text = record.id
    def running: Boolean = record.running

    // The name which is this run's alone.
    def name: Optional[Text] = if held then record.name else Unset

  // The tool the names are issued for.
  private val tool: Text = t"fume"

  // How many of the runs listed hold their names: those in flight, and the newest completed.
  // Fewer than the history, of which a dashboard's column shows a screenful at once, and few
  // enough of the machine's 250 animals to leave the other tools theirs.
  val named: Int = 40

  // The completed runs kept in memory. Old enough runs fall off the end: the daemon is
  // long-lived, and an unbounded history would grow without limit; the directory keeps the
  // rest, up to the retention setting.
  private val history: Int = 64

  private val mutex: Mutex = Mutex()

  // Both lists are newest-first.
  @scala.caps.unsafe.untrackedCaptures
  private var active0: List[Run] = Nil

  @scala.caps.unsafe.untrackedCaptures
  private var completed0: Optional[List[Run]] = Unset

  private def restore(record: RunRecord): RunRecord =
    if record.running then
      val corrected: RunRecord = record.copy(finished = record.started, outcome = RunRecord.aborted)
      Runs.write(corrected)
      corrected
    else
      record

  // The runs of `records`, which are newest first, with the names of the first `room` of them
  // taken from `names` again: a run whose name could be taken holds it; one whose name
  // something else now holds — it was issued while no daemon held it — is a run with no name
  // from here on, though its record on disk is left as it is; and a run beyond the first
  // `room`, or one called what a newer run is, keeps its name as what it was called, and no
  // more.
  def adopt(records: List[RunRecord], names: Names, room: Int): List[Run] =
    def recur(todo: List[RunRecord], room: Int, taken: List[Text], done: List[Run]): List[Run] =
      todo match
        case record :: tail =>
          val name: Optional[Text] = if room > 0 then record.name else Unset

          name match
            case name: Text if !taken.has(name) =>
              if names.claim(name, tool)
              then recur(tail, room - 1, name :: taken, Run(record, Unset, true) :: done)
              else recur(tail, room - 1, taken, Run(record.copy(name = Unset), Unset) :: done)

            case _ =>
              recur(tail, room - 1, taken, Run(record, Unset) :: done)

        case _ =>
          done.reverse

    recur(records, room, Nil, Nil)

  // The runs of `completed`, of which the first `room` may hold their names: the rest give
  // theirs back to `names`.
  def settle(completed: List[Run], names: Names, room: Int): List[Run] =
    val beyond: List[Run] = completed.skip(room.max(0))

    if !beyond.exists(_.held) then completed else
      beyond.each: run => run.name.let(names.release(_))
      completed.keep(room.max(0)) + beyond.map(_.copy(held = false))

  // The history, loaded from the runs directory on first use. A run this daemon has in flight
  // is already on disk, and is not history; a run the directory holds with no end — its
  // daemon died mid-run — is ended as aborted, and the record corrected. The newest runs'
  // names are taken again as they are loaded.
  private def completedRuns(): List[Run] = completed0.or:
    def inFlight(record: RunRecord): Boolean = active0.exists(_.id == record.id)
    val records: List[RunRecord] = Runs.load(history).filter(!inFlight(_)).map(restore)
    val loaded: List[Run] = adopt(records, Names.shared, named - active0.size)
    completed0 = loaded
    loaded

  // Leaves their names with the newest runs alone, the runs in flight first.
  private def resettle(): Unit =
    completed0.let: completed =>
      completed0 = settle(completed, Names.shared, named - active0.size)

  private def amend(id: Text)(lambda: Run => Run): Unit =
    active0 = active0.map: run => if run.id == id then lambda(run) else run

  private def persist(id: Text): Unit = active0.seek(_.id == id) match
    case run: Run => Runs.write(run.record)
    case _        => ()

  private def totals(totals: Optional[Doc.Totals]): Optional[RunRecord.Totals] = totals match
    case totals: Doc.Totals =>
      RunRecord.Totals(totals.passed, totals.failed, totals.aspirePassed, totals.aspireFailed)

    case _ =>
      Unset

  // Enters a starting run, returning the id by which it is later amended and completed, and
  // begins its job. The id is `reserved`, where the run needed one before it began, as a run
  // with a board does, whose gauge is its job's; `cancel` is what calls the run off, as an
  // interrupt would, and is the job's hook for as long as the run is in flight. The run is
  // issued its name here, once the history's names are held, so that it is not one of theirs.
  def start
    ( workspace: Text,
      client:    Text,
      invoker:   Text,
      classpath: List[Text],
      selection: List[Text],
      scheduled: List[Text],
      machine:   Text,
      platform:  Optional[Text] = Unset,
      reserved:  Optional[Text] = Unset )
    ( cancel: () => Unit )
    ( using Environment )
  :   Text =

    mutex:
      Runs.locate()
      val started: Instant over Unix = now()

      val id: Text = reserved.or(Runs.id(started))
      completedRuns()
      val name: Text = Names.shared.issue(tool)

      val record: RunRecord =
        RunRecord
          ( id, Fume.version, workspace, invoker, client, machine, started, Unset, Unset,
            classpath, selection, scheduled, Nil, Unset, platform, name )

      active0 = Run(record, Unset, true) :: active0
      resettle()
      Runs.write(record)
      Jobs.shared.begin(Inline.text(record.label), invoker, id = id)(cancel)
      record.id

  // Whether a run is in flight.
  def running(id: Text): Boolean = mutex(active0.exists(_.id == id))

  // How far a run in flight has got, said of its job: the gauge its board shows, and beneath
  // it the board's caption and the verdict so far.
  def progress(id: Text, activity: Activity): Unit =
    val state: List[Inline] =
      if activity.state.nil then activity.title
      else activity.title + List(Inline.Textual(t" · ")) + activity.state

    Jobs.shared.progress(id, activity.status, state)

  // Calls a run in flight off, by its job's hook: `false` for one which is not in flight in
  // this daemon. The run is completed by whatever is carrying it out, when it notices.
  def cancel(id: Text): Boolean = Jobs.shared.cancel(id)

  // Marks the suite a run is currently executing.
  def began(id: Text, suite: Text): Unit = mutex:
    amend(id): run => run.copy(current = suite)

  def record
    ( id:       Text,
      suite:    Text,
      passed:   Boolean,
      totals:   Optional[Doc.Totals],
      started:  Instant over Unix,
      events:   Optional[Text],
      captured: Boolean )
  :   Unit =

    mutex:
      amend(id): run =>
        val entry =
          RunRecord.Suite(suite, passed, started, now(), this.totals(totals), events, captured)

        val suites: List[RunRecord.Suite] = run.record.suites + List(entry)
        run.copy(record = run.record.copy(suites = suites), current = Unset)

      persist(id)

  // Completes a run, moving it out of the active list.
  def finish(id: Text, outcome: Outcome, totals: Optional[Doc.Totals]): Unit = mutex:
    val found: Optional[Run] = active0.seek(_.id == id)

    found match
      case run: Run =>
        val finished: Optional[Instant over Unix] = now()
        val word: Optional[Text] = outcome.show
        val counts: Optional[RunRecord.Totals] = this.totals(totals)

        val record: RunRecord =
          run.record.copy(finished = finished, outcome = word, totals = counts)

        val done: Run = Run(record, Unset, run.held)

        active0 = active0.filter(_.id != id)
        Runs.write(record)
        Jobs.shared.finish(id, outcome.job)
        // Typed first: the cons result's element type is otherwise still being inferred when
        // `keep` is resolved. The history may have been loaded from disk while this run was in
        // flight, and so hold its record already.
        val extended: List[Run] = done :: completedRuns().filter(_.id != id)
        completed0 = extended.keep(history)
        resettle()

      case _ =>
        ()

  def active: List[Run] = mutex(active0)
  def completed: List[Run] = mutex(completedRuns())

  // Deletes the oldest runs beyond `retention` from the runs directory, and forgets those of
  // them the history had: a run which is gone is listed no longer, and its name is given back.
  def prune(retention: Int): Unit = mutex:
    val gone: List[Text] = Runs.prune(retention)

    if !gone.nil then completed0.let: completed =>
      def pruned(run: Run): Boolean = gone.has(run.id)
      completed.filter(pruned(_)).each: run => run.name.let(Names.shared.release(_))
      completed0 = completed.filter(!pruned(_))

  // The name a run this daemon lists holds, if it holds one.
  def name(id: Text): Optional[Text] = mutex:
    (active0 + completedRuns()).seek(_.id == id).let(_.name)

  // A run by id — `last` for the newest — or by its name, from memory; or, by its id, from the
  // directory beyond the history the journal keeps. Of two runs the history has by one name,
  // which only a run whose name was given back can share, the newer is meant, which is the
  // one that holds it.
  def find(id: Text): Optional[Run] = mutex:
    val known: List[Run] = active0 + completedRuns()

    if id == t"last" then known.head else
      val found: Optional[Run] = known.seek(_.id == id).or(known.seek(_.record.name == id))

      found match
        case run: Run => run

        case _ =>
          Runs.read(id) match
            case record: RunRecord => Run(record, Unset)
            case _                 => Unset

  // Every run, newest first, the active ones first: the journal's, then the directory's.
  def all(limit: Int): List[Run] = mutex:
    val known: List[Run] = active0 + completedRuns()

    if known.size >= limit then known.keep(limit) else
      val ids: Set[Text] = known.map(_.id).to[Set]

      val more: List[Run] =
        Runs.load(limit).filter { record => !ids.has(record.id) }.map(Run(_, Unset))

      (known + more).keep(limit)
