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

import alphabets.hexLowerCase
import charsets.utf8Charset
import codepages.utf8Codepage
import filesystemBackends.javaBaseFilesystem
import logging.silentLogging
import providers.javaBaseProvider
import textSanitizers.skipSanitizer

// What the last run of a classpath taught about each of its suites — how many tests it ran and
// how long it took — kept on disk under the XDG state home (`~/.local/state/fume/forecasts`),
// one file per classpath, so the next run can say how far it has come before the suites have
// told it. Keyed by the classpath STRING, not its jars' fingerprint: a rebuild keeps its
// forecast. A suite that did not run keeps its last observation, so a run of one suite refines
// one line. Plain lines (`suite<TAB>tests<TAB>millis`): a cache, never a document.
//
// A file is named by the Blake3 digest of its classpath, as every digest of the family's is
// made (`Digests`). Fume named it by a SHA-256 digest before: a forecast kept under that name
// is still read, where there is none under the new one, and the next run writes the new.
object Forecasts:
  case class Observation(tests: Int, time: Duration)

  object Forecast:
    def empty: Forecast = Forecast(Map())

  // A classpath's forecast: an observation per suite it knows.
  final class Forecast(entries: Map[Text, Observation]):
    def apply(suite: Text): Optional[Observation] = entries(suite)
    def size: Int = entries.size
    def known(suite: Text): Boolean = entries.defines(suite)

  // The forecasts' directory, under Fume's state directory, which is Pyrocosm's to place;
  // `Unset` if the environment names no home to put it under.
  def directory(using Environment): Optional[Path on Linux] = Fume.statePath(t"forecasts")

  // The digest is hex, so the name is always admissible.
  private def file(directory: Path on Linux, classpath: Text): Path on Linux =
    unsafely(directory / t"${pyrocosm.Digests.of(classpath)}.tsv")

  // The file an earlier Fume kept the same forecast in.
  private[fume] def former(directory: Path on Linux, classpath: Text): Path on Linux =
    unsafely(directory / t"${classpath.digest[Sha2[256]].serialize[Hex]}.tsv")

  // One line of a forecast file as an entry, or nothing for a line that is not one.
  private def entry(line: Text): List[(Text, Observation)] = line.cut(t"\t") match
    case suite :: tests :: millis :: Nil =>
      val observation: Optional[Observation] =
        safely(tests.as[Int]).let: tests =>
          safely(millis.as[Long]).let: millis => Observation(tests, Duration(millis))

      observation.lay(Nil: List[(Text, Observation)]): observation => List(suite -> observation)

    case _ =>
      Nil

  // The entries of a forecast file: none when it is absent or cannot be read.
  private def read(path: Path on Linux): Map[Text, Observation] =
    if !path.existent() then Map()
    else safely(path.read[Text]).lay(Map())(_.cut(t"\n").bind(entry).to[Map])

  // What is known of `classpath`: its file's entries, or, where it has no file yet, those of
  // the file an earlier Fume kept.
  private def known(directory: Path on Linux, classpath: Text): Map[Text, Observation] =
    val path: Path on Linux = file(directory, classpath)
    if path.existent() then read(path) else read(former(directory, classpath))

  // The forecast for `classpath`, empty when there is none or it cannot be read.
  def load(classpath: Text, directory: Optional[Path on Linux]): Forecast =
    Forecast(directory.lay(Map()) { directory => known(directory, classpath) })

  private def millis(time: Duration): Long = (time.value*1000.0).round

  private def line(entry: (Text, Observation)): Text =
    t"${entry(0)}\t${entry(1).tests}\t${millis(entry(1).time)}"

  // The forecast with what a run's suites have taught it: one copy of the entries, which
  // every suite with totals is then written to in place.
  private def learn(entries: Map[Text, Observation], suites: List[RunRecord.Suite])
  :   Map[Text, Observation] =

    val registry: Registry[Text, Observation]^ = Map.thaw(entries)

    suites.each: run =>
      run.totals.let: totals =>
        registry(run.suite) = Observation(totals.total, run.duration)

    Map.freeze(registry)

  // Records a run's suites over the existing forecast; a suite without totals (a legacy or
  // forked run) teaches nothing, and a directory that could not be written is left as it is.
  def save(classpath: Text, suites: List[RunRecord.Suite], directory: Optional[Path on Linux])
  :   Unit =

    directory.let: directory =>
      if suites.exists(_.totals.present) then
        val path = file(directory, classpath)
        val entries: Map[Text, Observation] = learn(known(directory, classpath), suites)
        val content: Text = entries.to[List].map(line).join(t"\n") + t"\n"

        safely:
          if !directory.existent() then directory.create[Directory](CreateFlag.Parents)
          path.write(content)
