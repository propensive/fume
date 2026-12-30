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

import errorDiagnostics.emptyDiagnostics
import formatting.indentedJsonFormatting
import pyrocosm.{McpService, Tool}

// Fume as an MCP server: the tools an agent calls to ask about runs — the journal's and the
// persisted ones — their results and failures, the daemon's processes, and the tests a
// classpath declares; and the resources describing them. Served over MCP's streamable HTTP
// transport at `/mcp`: on a port of its own by the `mcp` service, which the daemon always
// runs and Pyrocosm's hub answers for, and on the dashboard's port whenever the dashboard serves.
//
// The server lives here, outside capture checking, because its specification is derived by
// synesthesia's macro from the annotated methods below, and the generated code is not
// capture-clean; the daemon's knowledge lives in the client, which registers its `Answers`
// before a request can arrive, and every tool delegates to it.
//
// No tool takes an optional parameter: synesthesia lists every parameter as required, so a
// tool with a sensible default is a tool of its own (`runs` and `runsIn`), and `last` names
// the newest run wherever a run id is taken, as a run's name names it. Every answer is a JSON
// value of an `Api` type, whose schema `fume://schema` serves.
//
// It is made from the server every Pyrocosm tool's is (`pyrocosm.McpServer`), which gives it its
// session, its version, its documentation, and the four tools every daemon answers: `daemon`,
// what it is and serves, and `jobs`, `job` and `cancel`, of the daemon's registry of jobs, in
// which every run in flight is one. Each is had by overriding it, since the specification is
// derived from the methods this object declares.
object McpServer extends pyrocosm.McpServer(t"fume"):
  def description: Text =
    t"Test and benchmark runs, their results, and the processes of the fume daemon"

  // A daemon whose client has registered nothing yet has no version to say.
  def release: Text = answers.let(_.version).or(t"0.0.0")

  override def daemon(): pyrocosm.McpServer.Daemon = super.daemon()
  override def jobs(): List[pyrocosm.McpServer.Job] = super.jobs()
  override def job(id: Text): List[pyrocosm.McpServer.Job] = super.job(id)

  // A run is a job under its own id, and is called off as one; `last` names the newest run
  // here as it does wherever a run is named, which the registry of jobs does not know.
  override def cancel(id: Text): Boolean = super.cancel(answering.resolve(id))

  // What the daemon knows, as the client supplies it.
  trait Answers:
    def version: Text
    def runs(limit: Int): List[Api.RunSummary]
    def runsIn(workspace: Text, limit: Int): List[Api.RunSummary]
    def run(id: Text): Api.RunDetail
    def results(run: Text): List[Api.TestResult]
    def suiteResults(run: Text, suite: Text): List[Api.TestResult]
    def failures(run: Text): Api.Failures
    def test(run: Text, test: Text): List[Api.TestResult]
    def benchmarks(run: Text): List[Api.TestResult]
    def captured(run: Text, suite: Text): Text
    def processes(): Api.Processes
    def suites(classpath: Text): List[Api.IndexedSuite]
    def tests(classpath: Text, terms: Text): List[Api.IndexedTest]
    def latest: Optional[Api.RunDetail]
    def launch(classpath: Text, terms: Text): Api.RunSummary
    // The id of the run a word names, `last` being the newest, and a run's name its own; any
    // other word is itself.
    def resolve(id: Text): Text

  @volatile
  private var answers: Optional[Answers] = Unset

  def register(answers: Answers): Unit = this.answers = answers

  private def answering: Answers =
    unsafely(answers.or(throw Api.Error(Api.Error.Reason.Unregistered)))

  @tool
  @about
    ( "The most recent runs of tests and benchmarks, newest first, runs in flight first; `limit` " +
      "caps how many" )
  def runs(limit: Int): List[Api.RunSummary] = answering.runs(limit)

  @tool
  @about("The most recent runs invoked from a working directory under `workspace`, newest first")
  def runsIn(workspace: Text, limit: Int): List[Api.RunSummary] = answering.runsIn(workspace, limit)

  @tool
  @about
    ( "One run in detail: its classpath, selection, each suite's totals, and whether results are " +
      "available; `id` may be a run's name, or `last`" )
  def run(id: Text): Api.RunDetail = answering.run(id)

  @tool
  @about
    ( "Every test of a run with its status, and its measurements for a benchmark, stress test or " +
      "profile; `run` may be a run's name, or `last`" )
  def results(run: Text): List[Api.TestResult] = answering.results(run)

  @tool
  @about
    ( "The tests of one suite of a run, by the suite's class name; `run` may be a run's name, " +
      "or `last`" )
  def suiteResults(run: Text, suite: Text): List[Api.TestResult] =
    answering.suiteResults(run, suite)

  @tool
  @about
    ( "The failing tests of a run with their diagnostics — message, stack trace, captured " +
      "values, expected and found — and any error that ended a suite; `run` may be a run's " +
      "name, or `last`" )
  def failures(run: Text): Api.Failures = answering.failures(run)

  @tool
  @about
    ( "One test of a run by its 6-hex id, moniker, or slash-joined path; `run` may be a run's " +
      "name, or `last`" )
  def test(run: Text, test: Text): List[Api.TestResult] = answering.test(run, test)

  @tool
  @about
    ( "The benchmarks, stress tests and profiles of a run with their records; `run` may be a " +
      "run's name, or `last`" )
  def benchmarks(run: Text): List[Api.TestResult] = answering.benchmarks(run)

  @tool
  @about
    ( "What a suite of a run printed outside its report, on stdout and stderr; `run` may be a " +
      "run's name, or `last`" )
  def captured(run: Text, suite: Text): Text = answering.captured(run, suite)

  @tool
  @about
    ( "The fume daemon's processes: the daemon itself, the services it serves, the runs in " +
      "flight with the tests they are executing, and the run it is working for another machine" )
  def processes(): Api.Processes = answering.processes()

  @tool
  @about
    ( "The test suites on a classpath, from its META-INF/services/probably.Suite index, without " +
      "running anything; the classpath is `:`-separated absolute jars and directories" )
  def suites(classpath: Text): List[Api.IndexedSuite] = answering.suites(classpath)

  @tool
  @about
    ( "The tests a classpath declares, from its static index, without running anything, narrowed " +
      "by space-separated selection terms as `fume list` takes them; empty terms list every test" )
  def tests(classpath: Text, terms: Text): List[Api.IndexedTest] = answering.tests(classpath, terms)

  @tool
  @about
    ( "Launch a run of the tests and benchmarks a classpath declares, narrowed by " +
      "space-separated selection terms as `fume run` takes them (`kind:bench`, a test id, a " +
      "moniker, `N=4..64`); answers at once with the run's summary, and `run`, `results` and " +
      "`failures` follow it as it goes" )
  def launch(classpath: Text, terms: Text): Api.RunSummary = answering.launch(classpath, terms)

  @resource("fume://schema")
  @about("The JSON Schema of every type the tools answer with, by name")
  def schema: Text = Api.schema(answering.version).in[Json].show

  @resource("fume://docs")
  @about("How to use this server: its tools, resources, vocabularies and the run directory")
  def docs: Text = documentation

  @resource("fume://runs/latest")
  @about("The newest run in detail, as `run` answers for `last`")
  def latest: Text = answering.latest.let(_.in[Json].show).or(t"{}")

  // The port the daemon serves this server on, from its start: none of its own (0) where
  // neither `mcp-port` nor `--mcp-port` says one, since the machine's hub answers for the
  // server at its own `/mcp`, and the port either names otherwise. Declared here, beside the
  // service which reads it, and named among Fume's settings as `ui.McpPort`.
  val listening: Tool.PortSetting =
    Tool.port(t"mcpPort", 0, t"the port on which the daemon serves the MCP server")

  // The `mcp` service, which the daemon runs for as long as it lives: Pyrocosm's own, which
  // the machine's hub answers for at its `/mcp`, beside every other tool's, and which serves
  // this server at `/mcp` on a port of its own only where one is set. The port is a setting
  // the service declares, so that its flag is read where the daemon starts as its keyword in
  // a configuration is. The dashboard chains the service's `answer` after its own assets.
  val service: McpService =
    unsafely(McpService(McpServer, listening.default, declared = List(listening.setting)))
