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

import pyrocosm.{Activity, Block}

// A run's display: Pyrocosm's `Board`, which a terminal shows while the run works and the
// dashboard shows beside it, fed from the run's model. Events only MARK it; `repaint`, called
// by a task of its own, rebuilds the board's content and progress from the model when
// something has changed since the last paint, so the thread consuming the run's events never
// renders, and a burst of events costs one repaint. What is Fume's own is what the board is
// painted with: the rows kept between paints, the dashboard's charts, and how its readers
// have turned the run's tests.
//
// The board is the one the terminal was given (`Boards.board`), or one made for the dashboard
// alone, where there is no screen. The gauge of a board whose run is a job has the job's id,
// so that the run is shown once wherever it is shown, as itself.
final class Display
  ( model:     Model,
    val title: Text,
    progress0: Optional[Progress]       = Unset,
    board0:    Optional[pyrocosm.Board] = Unset ):

  val board: pyrocosm.Board = board0.or(pyrocosm.Board(title))

  private val charts: Charts = Charts()
  private val memo: Blocks.RowMemo = Blocks.RowMemo()

  // How the dashboard's readers have turned the run's tests over several axes: the web
  // results', and the finished report's, layouts. The terminal's are always as declared.
  private val rotator: Rotator = Rotator()

  // What the run waits for before it begins, shown in place of its progress while it waits.
  @scala.caps.unsafe.untrackedCaptures
  @volatile
  private var held: Optional[Activity] = Unset

  def figures: Ledger[Text, pyrocosm.Figure] = charts.figures

  // The results as the terminal has them, and again for the dashboard, with its charts above
  // their tables (`Board#web`).
  def results: Sequence[Block] = board.content()
  def webResults: Sequence[Block] = board.web()

  // Marks the display, or paints it now when forced: the final state must always be shown.
  def refresh(force: Boolean = false): Unit = if force then repaint(force = true) else board.mark()

  // Paints if anything has been marked since the last paint, or when forced: the repaint task
  // forces one every second, so a time-left estimate ticks while the run is quiet.
  def repaint(force: Boolean = false): Unit = board.repaint(force)(paint())

  // Holds the run's progress at `activity`, or lets it go again.
  def hold(activity: Optional[Activity]): Unit =
    held = activity
    repaint(force = true)

  private def paint(): (Sequence[Block], Sequence[Activity]) = synchronized:
    val state = model.state()
    val document = Documenting.document(state)
    val content: Sequence[Block] = Blocks.board(state, document, memo = memo)

    // The web results, and the charts they carry, only while a dashboard can show them; laid
    // out as their tests have been turned, which is another document only once one has been.
    if Server.serving then
      val rotations: Rotations = rotator.rotations
      val figures = charts.refresh(state, rotations)

      val turned =
        if rotations == Rotations.none then document else Documenting.document(state, rotations)

      board.web() = Blocks.board(state, turned, figures, memo, rotator)

    val gauge: Activity = held.or(Blocks.progress(state, progress0))
    (content, Sequence(gauge.copy(id = board.job.or(gauge.id))))

  // Turns the test `action` is the button of, if it is one of this display's; the results are
  // the same until they are next painted, or reported.
  def turn(action: pyrocosm.Action): Boolean = rotator.press(action)

  // Whether any test of the run can be turned: whether the finished report might change.
  def turnable: Boolean = Documenting.turnable(model.state())

  // The finished run's report for the dashboard — its results table, its groups under their
  // charts, laid out as their tests have been turned, and whatever follows them.
  def report(extra: List[Block]): List[Block] = synchronized:
    val state = model.state()
    val rotations: Rotations = rotator.rotations
    val document = Documenting.document(state, rotations)
    Blocks.document(document, charts.refresh(state, rotations), rotator) + extra

  // The run's progress so far, for the dashboard's card of it.
  def activity: Optional[Activity] = board.activity
