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

import calendars.gregorianCalendar
import charsets.utf8Charset
import dysasymptotics.linearSize
import filesystemBackends.javaBaseFilesystem
import pyrocosm.{Filing, Frames}
import textSanitizers.skipSanitizer

// Where runs are persisted: one directory per run under `$XDG_STATE_HOME/fume/runs/`
// (`~/.local/state/fume/runs/`), holding the run's record, `run.tel`, rewritten as the run
// progresses; each suite's event frames, verbatim, as `events/<n>.bintel`; and whatever each
// suite printed outside its report, as `captured/<n>.txt`. The record is small and the frames
// are the source of truth: a run's results are replayed from them, through the same `Model` a
// live run folds into, whenever they are asked for — by the MCP server, for a run the journal
// has forgotten or a daemon that never saw it.
//
// A record replaces its predecessor atomically. A frame file is appended to as its suite goes,
// a batch of frames at a time (`Writer`): a suite's frames arrive over a whole suite, from
// wherever the suite runs, which is not the scope of one open file.
object Runs:
  // The directory, as the environment of the first invocation to locate it names it: a service
  // (the MCP server, serving outside any invocation) sees the daemon's own environment, which
  // need not name a home at all, so the located directory is remembered.
  private val located: Atomic[Optional[Path on Linux]] = Atomic.Ref.vacant[Path on Linux]

  def locate()(using Environment): Optional[Path on Linux] =
    val found: Optional[Path on Linux] = Fume.statePath(t"runs")

    found.let: path => located() = path
    found

  def directory: Optional[Path on Linux] = located().or:
    import environments.javaBaseEnvironment
    locate()

  private def directory(id: Text): Optional[Path on Linux] =
    directory.let: directory => unsafely(directory / id)

  // A run's id: the UTC time it started, to the second, and four hex digits of entropy, so ids
  // sort by time and two runs starting in one second — one per client — stay distinct.
  def id(started: Instant over Unix): Text =
    val shown: Text = (started in tz"UTC").show
    val digits: Text = shown.s.filter(_.isDigit).tt
    val date: Text = digits.keep(8)
    val time: Text = digits.skip(8).keep(6)
    val entropy: Text = Uuid()(using capricious.Random.secure).show.keep(4)
    t"$date-$time-$entropy"

  private def wellFormed(name: Text): Boolean =
    def legal(char: Char): Boolean = char.isDigit || char == '-' || (char >= 'a' && char <= 'f')
    name.length == 20 && name.s.forall(legal)

  def eventsFile(index: Int): Text =
    val number: Text = index.toString.tt
    t"events/$number.bintel"

  def capturedFile(index: Int): Text =
    val number: Text = index.toString.tt
    t"captured/$number.txt"

  // A file of a run's directory, by its name beneath it (`events/3.bintel`).
  private def file(id: Text, name: Text): Optional[Path on Linux] =
    directory(id).let: directory => safely(t"${directory.encode}/$name".as[Path on Linux])

  // Writes the record, replacing any earlier version atomically: a reader sees the old record
  // or the new, never a partial one.
  def write(record: RunRecord): Unit =
    directory(record.id).let: directory =>
      safely(directory / "run.tel").let(Filing.replace(_, RunRecord.write(record)))

  def read(id: Text): Optional[RunRecord] =
    file(id, t"run.tel").let(Filing.text(_)).let(RunRecord.read(_))

  // Every run's id, newest first: the well-formed names in the directory, which are
  // fixed-width digits and hex, so that their order as text is their order in time.
  def ids: List[Text] =
    import sortingAlgorithms.timsort

    directory.lay(Nil: List[Text]): directory =>
      val names: List[Text] = safely(directory.children.to[List]).or(Nil).map(_.name)
      names.filter(wellFormed(_)).order { (name: Text) => name.s }.reverse

  // The newest `limit` records that can be read.
  def load(limit: Int): List[RunRecord] =
    def recur(todo: List[Text], done: List[RunRecord]): List[RunRecord] = todo match
      case id :: tail =>
        read(id) match
          case record: RunRecord => recur(tail, record :: done)
          case _                 => recur(tail, done)

      case _ =>
        done.reverse

    recur(ids.keep(limit), Nil)

  // The bytes of a suite's frame file, or of its captured output.
  def bytes(id: Text, name: Text): Optional[Data] = file(id, name).let(Filing.data(_))

  def captured(id: Text, index: Int): Optional[Text] =
    bytes(id, capturedFile(index)).let: data => safely(data.read[Text])

  // Stores what a suite printed outside its report, in the sections the output log uses.
  def capture(id: Text, index: Int, captured: Captures.Captured): Boolean =
    if captured.empty then false else
      file(id, capturedFile(index)).lay(false): file =>
        Filing.replace(file, Captures.sections(captured))

  // Stores what a run recorded of which tests reach which code (see `Coverage.serialize`), and
  // answers where.
  def cover(id: Text, content: Text): Optional[Text] =
    file(id, t"coverage.tsv").let: file =>
      if Filing.replace(file, content) then file.encode else Unset

  // What `cover` stored for a run, if it stored anything.
  def coverage(id: Text): Optional[Text] = file(id, t"coverage.tsv").let(Filing.text(_))

  // Writes a suite's frames as they arrive, each with the 4-byte big-endian length the wire
  // gives it, so the file is the stream the suite produced, fingerprint first. The frames are
  // appended to the file a batch at a time, once those waiting come to `Writer.batch` bytes,
  // and when the writer is closed: so the file is opened as often as a buffered stream would
  // have written to it, and holds every whole frame of each batch which reached it.
  final class Writer(path: Path on Linux):
    private val mutex: Mutex = Mutex()

    // The frames waiting to be appended, the newest first, and how many bytes they come to.
    @scala.caps.unsafe.untrackedCaptures
    private var pending: List[Data] = Nil

    @scala.caps.unsafe.untrackedCaptures
    private var waiting: Int = 0

    private def flush(): Unit =
      if !pending.nil then
        val batch: Data = Frames.join(pending.reverse)
        pending = Nil
        waiting = 0
        safely(Eof(path).open(Write) { handle ?=> handle.write(Chain(batch)) }).unit

    def frame(data: Data): Unit = mutex:
      val framed: Data = Frames.frame(data)
      pending = framed :: pending
      waiting += framed.length
      if waiting >= Writer.batch then flush()

    def close(): Unit = mutex(flush())

  object Writer:
    val batch: Int = 64*1024

  // A writer of a suite's frame file, which is made, empty, as the writer is: `Unset` if it
  // could not be.
  def writer(id: Text, index: Int): Optional[Writer] =
    file(id, eventsFile(index)).let: file =>
      if Filing.replace(file, Array.empty[Byte]) then Writer(file) else Unset

  // A sink teeing every frame — the fingerprint included — into a writer, if there is one.
  def tee(writer: Optional[Writer], inner: EventStream.Sink^): EventStream.Sink^{inner} =
    new EventStream.Sink:
      def fingerprint(theirs: Data): Boolean =
        writer.let(_.frame(theirs))
        inner.fingerprint(theirs)

      def frame(frame: Data): Unit =
        writer.let(_.frame(frame))
        inner.frame(frame)

  // Deletes the oldest runs beyond `retention`, and any directory of a run that never wrote a
  // record: the ids of those it deleted.
  def prune(retention: Int): List[Text] =
    val surplus: List[Text] = ids.skip(retention.max(0))
    surplus.each: id => directory(id).let(Filing.wipe(_))
    surplus

  // How far a run's results can be served: every suite's frames readable (`available`), some
  // of them (`partial`), none because the suites' event schema is not this fume's
  // (`incompatible`), or none at all (`none`).
  case class Replayed(state: Model.State, availability: Text)

  private val replayed: scala.collection.concurrent.TrieMap[Text, Replayed] =
    scala.collection.concurrent.TrieMap()

  private val fingerprint: Data = probably.Streamer.fingerprint

  def replay(record: RunRecord): Replayed =
    def compute(): Replayed =
      val model = Model()
      var readable: Int = 0
      var incompatible: Int = 0

      def handle(frame: Data): Unit = model.handle(probably.Streamer.read(frame))

      def replaySuite(suite: RunRecord.Suite): Unit =
        val data: Optional[Data] = suite.events.let: name => bytes(record.id, name)

        data.let: data =>
          val chunks: Chain[Data] = Chain(data)

          pyrocosm.Frames.split(chunks) match
            case first #:: rest =>
              if !Array.same(first, fingerprint) then incompatible += 1
              else
                readable += 1
                model.enter(suite.suite)
                // A frame that cannot be read ends the suite's replay, keeping what came before.
                safely(rest.each(handle)).unit

            case _ =>
              ()

      record.suites.each(replaySuite)

      model.finish()

      val availability: Text =
        if readable == 0 then (if incompatible > 0 then t"incompatible" else t"none")
        else if readable == record.suites.size then t"available"
        else t"partial"

      Replayed(model.state(), availability)

    // A finished run's frames never change, so its replay is kept; a run in flight is replayed
    // afresh each time, since its live model, where this daemon has it, is preferred anyway.
    if record.running then compute()
    else
      val cached: Optional[Replayed] = replayed.getOrElse(record.id, Unset)

      cached.or:
        val result: Replayed = compute()
        if replayed.size > 8 then replayed.clear()
        replayed(record.id) = result
        result
