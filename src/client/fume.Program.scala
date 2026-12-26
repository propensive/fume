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

import probates.cancelProbate

// A program of suites: what `fume run --program` runs where there is no JVM, and so no
// classpath to find a suite on by its name. Scala.js, Scala Native and a WebAssembly component
// are each linked into one program, with every suite it will ever run inside it; an APK's
// classes are run on a device, which fume's own JVM cannot load them from. Something else
// builds the program, as something else builds a classpath.
//
// The program is a command, and fume asks two things of it, by the arguments it adds:
//
//   <command> --suites                     names its suites on standard output, one to a line
//   <command> --frames <suite> <term>…     runs that suite, writing its events to standard
//                                          output as `probably.Streamer` frames them
//
// which is what `probably.Standalone` does for a suite on a classpath, so a run is read, shown
// and recorded as any other is. Whatever the suite prints goes to standard error.
//
// A command of one word is a file, and is run by what runs such a file: `node` for a `.js`
// script, `wasmtime` for a `.wasm` component, and itself otherwise. A command of several words
// is run as it is written, which is how a program is given a runtime's options, or run on a
// device (`adb exec-out …`).
object Program:
  // What scala-wasm's components need of wasmtime: the proposals their code is compiled to.
  private val wasmtime: List[Text] =
    List(t"wasmtime", t"run", t"-W", t"function-references,gc,exceptions")

  // The command as it was written, as its words: split at spaces, but for a part in single or
  // double quotes, which is one word, or part of one, without them.
  def words(text: Text): List[Text] =
    val found: scala.collection.mutable.ListBuffer[Text] = scala.collection.mutable.ListBuffer()
    val word: java.lang.StringBuilder = java.lang.StringBuilder()
    var quote: Char = ' '
    var open: Boolean = false

    text.s.foreach: char =>
      if quote != ' ' then
        if char == quote then quote = ' ' else word.append(char)
      else if char == '\'' || char == '"' then
        quote = char
        open = true
      else if char == ' ' then
        if open || word.length > 0 then found.append(word.toString.tt)
        word.setLength(0)
        open = false
      else word.append(char)

    if open || word.length > 0 then found.append(word.toString.tt)
    found.toList.to(List)

  // The program a `--program` operand names, and the word for where it runs: the one given
  // with `--platform`, or else what the file's name says of it.
  def apply(text: Text, platform: Optional[Text]): Optional[Program] = words(text) match
    case file :: Nil if file.ends(t".js") =>
      Program(List(t"node", file), platform.or(t"js"), file)

    case file :: Nil if file.ends(t".wasm") =>
      Program(wasmtime + List(file), platform.or(t"wasi"), file)

    case file :: Nil =>
      Program(List(file), platform.or(t"native"), file)

    case first :: rest =>
      Program(first :: rest, platform.or(t"native"), text)

    case _ =>
      Unset

case class Program(command: List[Text], platform: Text, name: Text):
  // The suites linked into the program, as it names them; none, if it could not be run.
  def suites()(using Monitor, WorkingDirectory, Environment): List[Text] =
    safely:
      val job = sh"$command --suites".fork[Text]()
      val errors = async(job.errorText())
      val output: Text = job.await()
      scala.caps.unsafe.unsafeAssumeSeparate(safely(errors.await()))
      output.cut(t"\n").map(_.trim).filter(_ != t"")

    . or(Nil)

  def frames(suite: Text, args: List[Text])
    ( sink:     EventStream.Sink^,
      abort:    () => Boolean,
      captured: (Text, Text) => Unit )
    ( using Monitor, WorkingDirectory, Environment )
  :   Optional[EventStream.Outcome] =

    EventStream.program(command, suite, args)(sink, abort, captured)
