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

import Doc.{Column, Datum, Document, Group, Spark, Status, SummaryRow}
import dysasymptotics.linearSize
import probably.TestEvent
import pyrocosm.{Block, Glyph, Inline, Tone}

// Fume's report as Pyrocosm's semantic blocks: what each datum, table and group *is*, with the
// appearance left to whichever renderer shows it. The static report (`Render`) still draws its
// own teletype for now; the live board is built from these.
object Blocks:
  private def toned(tone: Tone, text: Text): Inline = Inline.Toned(tone, Inline.text(text))

  private def glyph(tone: Tone, glyph: Glyph): Inline =
    Inline.Toned(tone, List(Inline.Symbol(glyph)))

  def mark(status: Status): List[Inline] = status match
    case Status.Pass        => List(glyph(Tone.Success, Glyph.Check))
    case Status.Fail        => List(glyph(Tone.Failure, Glyph.Cross))
    case Status.Throws      => List(glyph(Tone.Warning, Glyph.Warning))
    case Status.CheckThrows => List(toned(Tone.Failure, t"‼"))
    case Status.Mixed       => List(toned(Tone.Info, t"?"))
    case Status.Suite       => Nil
    case Status.Bench       => List(toned(Tone.Accent, t"*"))
    case Status.Stress      => List(toned(Tone.Accent, t"≈"))
    case Status.Profile     => List(toned(Tone.Accent, t"%"))
    case Status.AspirePass  => List(glyph(Tone.Success, Glyph.ArrowUp))
    case Status.AspireFail  => List(glyph(Tone.Warning, Glyph.ArrowDown))

  def time(nanos: Long): Inline = Inline.Amount(nanos.toDouble/1e9, t"s")
  def memory(bytes: Long): Inline = Inline.Amount(bytes.toDouble, t"B")

  def rate(perSecond: Long): List[Inline] =
    List(Inline.Numeral(perSecond.toDouble, 0), toned(Tone.Accent, t" op/s"))

  def datum(value: Datum): List[Inline] = value match
    case Datum.Blank                => Nil
    case Datum.Gap                  => List(toned(Tone.Muted, t"–"))
    case Datum.Str(text)            => Inline.text(text)
    case Datum.Title(name, depth)   => Inline.text(t"${t"  "*depth}$name")
    case Datum.Num(number)          => List(Inline.Numeral(number.toDouble, 0))
    case Datum.Time(nanos)          => List(time(nanos))
    case Datum.Memory(bytes)        => List(memory(bytes))
    case Datum.Hash(id)             => List(Inline.Reference(id))
    case Datum.Mark(status)         => mark(status)
    case Datum.Rate(perSecond)      => rate(perSecond)
    case Datum.Percent(fraction)    => List(Inline.Numeral(fraction*100, 1), Inline.Textual(t"%"))
    case Datum.Conf(percentile, bp) => Inline.text(t"P$percentile ±${Figures.percent(bp)}%")

    case Datum.Ratio(factor) =>
      if factor == 1.0 then List(Inline.Symbol(Glyph.Star)) else List(Inline.Numeral(factor, 2))

    case Datum.Delta(inner, negative) =>
      toned(Tone.Accent, if negative then t"-" else t"+") :: datum(inner)

  private def column(column: Column): Block.Column =
    val sizing =
      if column.stretch then Block.Sizing.Stretch
      else if column.numeric then Block.Sizing.Rigid
      else Block.Sizing.Paragraph

    val alignment = if column.numeric then Block.Alignment.End else Block.Alignment.Start
    Block.Column(Inline.text(column.title), alignment, sizing, column.numeric)

  // A table's title, with the test's hash on a line of its own beneath it.
  private def caption(ref: TestEvent.Ref): List[Inline] =
    List(Inline.Emphasis(Inline.text(ref.name)), Inline.Break(), Inline.Reference(ref.id))

  def kindTitle(kind: Text): Text = kind match
    case t"bench"   => t"Benchmarks"
    case t"stress"  => t"Stress"
    case t"profile" => t"Profile"
    case _          => t"Tests"

  // The button turning a test laid out by several axes, and beside it the layout it has now,
  // rows × columns: for the dashboard, which has a `rotator` to hear the press. A table of
  // one layout only, and any table in the terminal, has none.
  private def turning(ref: TestEvent.Ref, axes: List[Text], rotator: Optional[Rotator])
  :   List[Inline] =

    rotator.lay(Nil: List[Inline]): rotator =>
      if axes.size < 2 then Nil else
        val destination: Inline.Destination = Inline.Destination.Internal(rotator.action(ref.id))
        val icon: Inline = Inline.Icon(Rotations.icon, t"Turn the axes")
        val button: Inline = Inline.Link(destination, List(icon))
        List(Inline.Textual(t"  "), button, toned(Tone.Muted, Rotations.describe(axes)))

  // A block of a group, with the chart standing above it when the web dashboard has drawn
  // one (`figures` is empty for the terminal): a table's chart precedes it, and the stress
  // sparkline gives way to its chart.
  def block
    ( block:   Doc.Block,
      group:   Optional[Text]                = Unset,
      figures: Ledger[Text, pyrocosm.Figure] = Ledger(),
      rotator: Optional[Rotator]             = Unset )
  :   List[Block] =

    def figure(table: Text): List[Block] =
      group.lay(Nil: List[Block]): group =>
        figures(t"$group#$table").lay(Nil: List[Block]): figure => List(Block.Figure(figure))

    block match
    case Doc.Block.Table(title, columns, rows, highlight, axes) =>
      val rows0: List[Block.Row] = rows.indexed.map: (cells, index) =>
        val tone: Optional[Tone] = if highlight.has(index.n0) then Tone.Success else Unset
        Block.Row(cells.map { (cell: Datum) => Block.Cell(datum(cell)) }, tone)

      val table: Block = Block.Table(columns.map(column), rows0)

      title.lay(figure(t"plain") + List(table)): ref =>
        Block.Paragraph(caption(ref) + turning(ref, axes, rotator)) :: figure(ref.id) + List(table)

    case Doc.Block.Sparkline(steps, sequence) if !figure(t"stress").nil =>
      figure(t"stress")

    case Doc.Block.Sparkline(steps, sequence) =>
      val series: List[Block.Series] = sequence.map: (spark: Spark) =>
        val levels = spark.cells.map: (cell: Optional[(Int, Boolean)]) =>
          cell.lay(0.0): (level, _) => level.toDouble

        Block.Series(Inline.text(spark.label), levels)

      val legend: Block =
        Block.Paragraph(List(toned(Tone.Muted, t"N: ${steps.map(_.show).join(t", ")}")))

      val sustained: List[Block] = sequence.bind: (spark: Spark) =>
        spark.sustained.lay(Nil: List[Block]): (n, throughput) =>
          val label: Inline = Inline.Textual(t"${spark.label}: sustained ")
          val prefix = List(label, Inline.Numeral(n.toDouble, 0), Inline.Textual(t" @ "))
          List(Block.Paragraph(prefix + rate(throughput)))

      legend :: Block.Chart(Block.Chart.Kind.Sparkline, series) :: sustained

    case Doc.Block.Histogram(title, total, frames) =>
      val series: List[Block.Series] = frames.map: (frame: TestEvent.Hotspot) =>
        val percent = Figures.percent(Figures.basisPoints(frame.samples.toDouble, total.toDouble))
        val method: Inline = Inline.Textual(t"${frame.className}#${frame.method}")
        Block.Series(List(method, toned(Tone.Muted, t" $percent%")), List(frame.samples.toDouble))

      val chart = Block.Chart(Block.Chart.Kind.Histogram, series)
      title.lay(List(chart)): ref => List(Block.Paragraph(caption(ref)), chart)

    case Doc.Block.Pending(refs) =>
      val items = refs.map: (ref: TestEvent.Ref) =>
        val lead = List(glyph(Tone.Muted, Glyph.Pending), Inline.Textual(t" "))
        val name = List(Inline.Reference(ref.id), Inline.Textual(t" "), toned(Tone.Muted, ref.name))
        Block.Item(List(Block.Paragraph(lead + name)))

      List(Block.Listing(false, items))

  def group
    ( group:   Group,
      figures: Ledger[Text, pyrocosm.Figure] = Ledger(),
      rotator: Optional[Rotator]             = Unset )
  :   Block =

    val suiteName: Text = group.suite.let(_.name).or(t"")
    val key: Text = Charts.key(group.suite, group.kind, t"")

    if group.pending then
      val title = toned(Tone.Muted, t" ${kindTitle(group.kind)}: ")
      Block.Paragraph(List(glyph(Tone.Muted, Glyph.Pending), title, Inline.Textual(suiteName)))
    else
      val reference: List[Inline] =
        group.suite.let { ref => List(Inline.Reference(ref.id), Inline.Textual(t" ")) }.or(Nil)

      val kind: Inline = Inline.Textual(kindTitle(group.kind))
      val name: Inline = Inline.Emphasis(Inline.text(suiteName))
      val heading = Block.Heading(3, reference + List(kind, Inline.Textual(t" "), name))
      val prefix = key.skip(1, Rtl)

      val blocks: List[Block] =
        group.blocks.bind: (block0: Doc.Block) => block(block0, prefix, figures, rotator)

      Block.Group(heading :: blocks)

  // The global results table, one row per test.
  def results(rows: List[SummaryRow]): Optional[Block] =
    if rows.nil then Unset else
      val showStats = !rows.all(_.count < 2)
      val timeTitle = if showStats then t"Avg" else t"Time"

      def title(row: SummaryRow): List[Inline] =
        val text = t"${t"  "*Documenting.depth(row.ref)}${row.ref.name}"

        if row.status == Status.Suite then List(Inline.Emphasis(Inline.text(text)))
        else Inline.text(text)

      def timing(nanos: Long, shown: Boolean): List[Inline] =
        if !shown || nanos == 0L then Nil else List(time(nanos))

      Block.Table
        ( List
            ( Block.Column(Nil, sizing = Block.Sizing.Rigid),
              Block.Column(Inline.text(t"Hash"), sizing = Block.Sizing.Rigid),
              Block.Column(Inline.text(t"Test"), sizing = Block.Sizing.Stretch),
              Block.Column(Inline.text(t"Count"), Block.Alignment.End, Block.Sizing.Rigid, true),
              Block.Column(Inline.text(t"Min"), Block.Alignment.End, Block.Sizing.Rigid, true),
              Block.Column(Inline.text(timeTitle), Block.Alignment.End, Block.Sizing.Rigid, true),
              Block.Column(Inline.text(t"Max"), Block.Alignment.End, Block.Sizing.Rigid, true) ),
          rows.map: (row: SummaryRow) =>
            val count: List[Inline] =
              if row.count == 0 then Nil else List(Inline.Numeral(row.count.toDouble, 0))

            Block.Row(List
              ( Block.Cell(mark(row.status)),
                Block.Cell(List(Inline.Reference(row.ref.id))),
                Block.Cell(title(row)),
                Block.Cell(count),
                Block.Cell(timing(row.min, row.count >= 2)),
                Block.Cell(timing(row.avg, true)),
                Block.Cell(timing(row.max, row.count >= 2)) )) )

  // The rows of the live table, kept between refreshes: a row is rebuilt only when its entry
  // (a new object whenever it changes) or its running state has, so an unchanged test keeps
  // the SAME row object, which is how a frontend can tell it need not be drawn again. A line
  // has no equality of its own (the events an entry holds have none), so a row is keyed by
  // where its line stands — the suite's path, or the entry's scope, path and id — and kept
  // beside the suite's ref or the entry it was made from, which an unchanged line still holds
  // as the very same object. Two lines which share a key only cost each other their rows. The
  // map is rebuilt from the lines each refresh, so a stale line's row is dropped rather than
  // kept for ever: the rows of the refresh under way are written in place, a row at a time,
  // and become the map the next refresh reads when it begins.
  final class RowMemo:
    private type Subject = TestEvent.Ref | Model.Entry

    @scala.caps.unsafe.untrackedCaptures
    private var previous: Map[Text, (Subject, Boolean, Block.Row)] = Map()

    private val current: Registry.Shared[Text, (Subject, Boolean, Block.Row)] = Registry.Shared()

    def begin(): Unit =
      previous = current: rows =>
        val kept: Map[Text, (Subject, Boolean, Block.Row)] = rows.snapshot()
        rows.clear()
        kept

    def row(line: Model.Line, running: Boolean)(make: => Block.Row): Block.Row =
      val subject: Subject = line match
        case Model.Line.SuiteLine(ref)   => ref
        case Model.Line.EntryLine(entry) => entry

      val key: Text = line match
        case Model.Line.SuiteLine(ref) =>
          t"s:${ref.path.join(t"/")}"

        case Model.Line.EntryLine(entry) =>
          t"e:${entry.scope}:${entry.ref.path.join(t"/")}#${entry.ref.id}"

      val kept: Optional[(Subject, Boolean, Block.Row)] = previous(key)

      val row: Block.Row =
        kept.let: triple =>
          if same(triple(0), subject) && triple(1) == running then triple(2) else Unset
        .or(make)

      current(_.put(key, (subject, running, row)))
      row

    private def same(left: Subject, right: Subject): Boolean = (left, right) match
      case (left: AnyRef, right: AnyRef) => left eq right

  // The live table of scheduled checks: what is running, what has finished, what waits.
  def live(state: Model.State, memo: RowMemo = RowMemo()): Optional[Block] =
    val active: List[Text] = state.active.map(_.id)

    val checks: Boolean =
      state.lines.exists:
        case Model.Line.EntryLine(entry) => entry.kind.or(t"check") == t"check"
        case _                           => false

    if !checks then Unset else
      memo.begin()

      val rows: List[Block.Row] = state.lines.map:
        case line @ Model.Line.SuiteLine(ref) =>
          memo.row(line, false):
            val text = t"${t"  "*Documenting.depth(ref)}${ref.name}"
            val hash = Block.Cell(List(Inline.Reference(ref.id)))
            val name = Block.Cell(List(Inline.Emphasis(Inline.text(text))))
            Block.Row(List(Block.Cell(Nil), hash, name, Block.Cell(Nil), Block.Cell(Nil)))

        case line @ Model.Line.EntryLine(entry) =>
          val running = active.has(entry.ref.id)

          memo.row(line, running):
            val idle =
              entry.completions.nil && entry.benches.nil && entry.strains.nil &&
                entry.hotspots.absent

            val mark0: List[Inline] =
              if running then List(glyph(Tone.Accent, Glyph.Running))
              else if idle then List(glyph(Tone.Muted, Glyph.Pending))
              else mark(Documenting.entryStatus(entry))

            val count: List[Inline] =
              if entry.completions.nil then Nil
              else List(Inline.Numeral(entry.completions.size.toDouble, 0))

            val timing: List[Inline] =
              entry.benches.head.lay(averageTime(entry)): bench => List(time(bench.mean.toLong))

            val text = t"${t"  "*Documenting.depth(entry.ref)}${entry.ref.name}"
            val hash = Block.Cell(List(Inline.Reference(entry.ref.id)))
            val name = Block.Cell(Inline.text(text))
            val cells = List(Block.Cell(mark0), hash, name, Block.Cell(count), Block.Cell(timing))
            Block.Row(cells, if running then Tone.Accent else Unset)

      Block.Table
        ( List
            ( Block.Column(Nil, sizing = Block.Sizing.Rigid),
              Block.Column(Inline.text(t"Hash"), sizing = Block.Sizing.Rigid),
              Block.Column(Inline.text(t"Test"), sizing = Block.Sizing.Stretch),
              Block.Column(Inline.text(t"Count"), Block.Alignment.End, Block.Sizing.Rigid, true),
              Block.Column(Inline.text(t"Time"), Block.Alignment.End, Block.Sizing.Rigid, true) ),
          rows )

  private def averageTime(entry: Model.Entry): List[Inline] =
    val durations: List[Long] = entry.completions.map: completion => completion(1).duration
    if durations.nil then Nil else List(time(durations.fold(0L)(_ + _)/durations.size))

  // The whole run's progress as an activity: the tests finished, of the total — exact from a
  // schedule, forecast from the last run of the classpath when there is one — captioned with
  // the suite in flight and the time left, and the verdict so far: green, or how many tests
  // have failed. A count, not an indeterminate gauge, when no total is known: an animating
  // status would have the board repainted many times a second whether or not anything happened.
  def progress(state: Model.State, progress: Optional[Progress] = Unset): pyrocosm.Activity =
    val entries: List[Model.Entry] =
      state.lines.bind[List[Model.Entry], Model.Entry, List[Model.Entry]]:
        case Model.Line.EntryLine(entry) => List(entry)
        case _                           => Nil

    val active: List[Text] = state.active.map(_.id)

    // A named predicate rather than a block lambda, which crashes the 3.9.0-p16 compiler
    // inside implicit search (`wildApprox` assertion) when passed to `count` or `filter`.
    def finished(entry: Model.Entry): Boolean =
      val recorded =
        !entry.completions.nil || !entry.benches.nil || !entry.strains.nil || entry.hotspots.present

      recorded && !active.has(entry.ref.id)

    def failing(entry: Model.Entry): Boolean =
      entry.completions.exists: completion => Status.of(completion(1).outcome).failed

    val done: Int = entries.count(finished(_))
    val failures: Int = entries.count(failing(_)) + state.fatals.size

    val total: Optional[Int] =
      if state.scheduled then entries.size else progress.let(_.forecastTotal)

    // Named rather than a lambda around the interpolations (the 3.9.0-p16 `wildApprox` crash).
    def scheduledCaption(progress: Progress): Text =
      val current: Int = if progress.current.present then 1 else 0
      val index: Int = (progress.finished + current).min(progress.total)
      t"suite $index/${progress.total} · $done/${entries.size}"

    def captionOf(progress: Progress): Text =
      if state.scheduled then scheduledCaption(progress) else progress.caption(done)

    val plain: Text =
      if state.scheduled then t"$done/${entries.size}" else t"${Figures.grouped(done)} done"

    val caption: Text = progress.lay(plain)(captionOf(_))

    val status: pyrocosm.Status = total.lay(pyrocosm.Status.Reckoning(done.toLong, Unset)): total =>
      val fraction: Double = if total == 0 then 0.0 else (done.toDouble/total).min(1.0)
      pyrocosm.Status.Fraction(fraction)

    val verdict: Inline =
      if failures == 0 then Inline.Toned(Tone.Success, Inline.text(t"green so far"))
      else if failures == 1 then Inline.Toned(Tone.Failure, Inline.text(t"1 failure"))
      else Inline.Toned(Tone.Failure, Inline.text(t"${failures.toString} failures"))

    pyrocosm.Activity(t"progress", Inline.text(caption), status, state = List(verdict))

  // The details of the failed tests, as tables: for each, its dissected predicate — one row
  // for every subexpression which was evaluated, the whole predicate first, each set under its
  // place in the line when the predicate was written on one — and, for an equality, the
  // contrast of its two sides. A failure which recorded neither has nothing to tabulate.
  def failures(document: Document): List[Block] =
    val space: Text = t"\u00a0"

    def dissection(rows: List[TestEvent.DissectRow]): Block =
      val origin: Int = rows.head.let(_.start).or(0)

      // Only a predicate short enough not to wrap is laid out as it was written.
      val aligned: Boolean =
        !rows.exists(_.code.contains(t"\n")) &&
          rows.all: row => (row.start - origin).max(0) + row.code.length <= 60

      val rows0: List[Block.Row] = rows.map: (row: TestEvent.DissectRow) =>
        val indent: Text =
          if aligned then space*(row.start - origin).max(0) else space*(row.depth*2)

        val failing: Boolean = row.depth == 0 || row.kind == t"thrown"
        val expression: Text = t"$indent${row.code.sub(t"\n", t" ")}"

        Block.Row
          ( List(Block.Cell(Inline.text(expression)), Block.Cell(Inline.text(row.value))),
            if failing then Tone.Failure else Unset )

      Block.Table
        ( List
            ( Block.Column(Inline.text(t"Expression"), sizing = Block.Sizing.Rigid),
              Block.Column(Inline.text(t"Value"), sizing = Block.Sizing.Stretch) ),
          rows0 )

    def comparison(rows: List[TestEvent.CompareRow]): Block =
      val rows0: List[Block.Row] = rows.map: (row: TestEvent.CompareRow) =>
        val label: Text = if row.label == t"" then t"•" else row.label

        Block.Row
          ( List
              ( Block.Cell(Inline.text(t"${space*(row.depth*2)}$label")),
                Block.Cell(Inline.text(row.left)),
                Block.Cell(Inline.text(row.right)) ),
            if row.kind == t"different" then Tone.Failure else Unset )

      Block.Table
        ( List
            ( Block.Column(Nil, sizing = Block.Sizing.Rigid),
              Block.Column(Inline.text(t"Expected"), sizing = Block.Sizing.Stretch),
              Block.Column(Inline.text(t"Observed"), sizing = Block.Sizing.Paragraph) ),
          rows0 )

    def tables(details: List[TestEvent]): List[Block] = details.bind: (detail: TestEvent) =>
      detail match
        case TestEvent.DetailDissection(_, _, rows, reproducible) =>
          val warning: List[Block] =
            if reproducible then Nil else
              List:
                Block.Paragraph:
                  List:
                    toned
                      ( Tone.Failure,
                        t"The predicate did not fail when it was evaluated again." )

          dissection(rows) :: warning

        case TestEvent.DetailCompare(_, _, _, rows) =>
          if rows.size > 1 then List(comparison(rows)) else Nil

        case _ =>
          Nil

    document.failures.bind: (failure: (TestEvent.Ref, List[TestEvent])) =>
      val blocks: List[Block] = tables(failure(1))
      if blocks.nil then Nil else Block.Paragraph(caption(failure(0))) :: blocks

  // The board: the live table of checks, then every measurement group, with the dashboard's
  // charts among them when given.
  def board
    ( state:    Model.State,
      document: Document,
      figures:  Ledger[Text, pyrocosm.Figure] = Ledger(),
      memo:     RowMemo                       = RowMemo(),
      rotator:  Optional[Rotator]             = Unset )
  :   Sequence[Block] =

    val blocks: List[Block] =
      live(state, memo).lay(Nil: List[Block])(List(_)) +
        document.groups.map(group(_, figures, rotator)) + failures(document)

    blocks.to[Sequence]

  def board(state: Model.State): Sequence[Block] = board(state, Documenting.document(state))

  // The finished report's blocks: the results table and the groups.
  def document
    ( document: Document,
      figures:  Ledger[Text, pyrocosm.Figure] = Ledger(),
      rotator:  Optional[Rotator]             = Unset )
  :   List[Block] =

    results(document.results).lay(Nil: List[Block])(List(_)) +
      document.groups.map(group(_, figures, rotator)) + failures(document)
