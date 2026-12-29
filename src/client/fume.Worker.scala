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

import dysasymptotics.linearSize
import environments.javaBaseEnvironment
import probates.cancelProbate
import pyrocosm.{Blobs, Channel, Peer, PeerService}

// This daemon as a WORKER: a `Tool.Service` that listens (on `listen-port`, 8091 by default)
// for a controller — a fume on another machine, invoked with `--machine <this machine>` — and runs
// the selection it sends exactly as a local `fume run` would, except that every suite's event
// frames are forwarded to the controller, undecoded, instead of folding into a board here. The
// controller shows, journals and serves the run; this daemon journals it too, as a run by
// `RunRecord.remote`, so its own dashboard shows what it ran and for whom.
//
// One run at a time: a second controller is refused as `busy` in the handshake. A worker only
// runs suites that can stream events; a classpath whose Probably predates the event protocol
// ends each suite as `legacy`, which the controller reports.
object Worker:
  private val running: Atomic[Boolean] = Atomic(false)

  // The listener as every tool's for other machines is made (`PeerService`): Pyrocosm's
  // handshake, by this machine's identity and the token `listen-token` names (a file, or the
  // secret itself; without it, the machine's own token, generated on first use), saying the
  // words of `capability` to each controller. It starts only where it is asked for: by `listen`
  // in a configuration, with the daemon, or by `fume listen`, until that is stopped. What is
  // Fume's is the exchange after the handshake (`run`), and that one run at a time is taken.
  val service: PeerService[Relay] = new PeerService[Relay](t"fume", t"listen", fume.ui.ListenPort):
    def version: Text = Fume.version
    def codec: Channel.Codec[Relay] = Relay.codec
    override def token: Optional[Setting of Text] = fume.ui.ListenToken
    override def gate(): Optional[Text] = if running() then Peer.Refusal.busy else Unset
    def handle(session: Peer.Session[Relay])(using Monitor): Unit = Worker.run(session)

  // Waits for the load average to fall below `target`, silently: the controller has the
  // terminal, and the wait is theirs to report.
  private def settle(target: Double, aborted: Atomic[Boolean])(using Monitor): Unit =
    Load.average.let: load =>
      if load >= target && !aborted() then
        snooze(0.2*Second)
        settle(target, aborted)

  // A rejection, with its code's text beside its reason: the controller reports the code as the
  // cause of its own, and prints the reason as it arrives.
  private def rejection(variant: Int, reason: Text): Relay =
    Relay.Rejected(FumeBolts(FumeBolts.rejection, variant).text, reason)

  // One controller's connection: the plan, the blobs it lacks, then the run.
  private def run(session: Peer.Session[Relay])(using Monitor): Unit =
    running() = true

    try
      session.receive() match
        case Channel.Frame.Message(Relay.Plan(entries, suites, arguments, maxLoad)) =>
          Blobs.store match
            case store: Blobs.Store =>
              session.send(Relay.Need(store.missing(entries.map(_.digest))))
              val assembly = Blobs.Assembly(store)

              // Blobs arrive until `start`; a chunk whose digest lies ends the run.
              val gathered: Blobs.Gathered =
                Blobs.gather(session, assembly)
                  ( _ match
                      case Relay.Blob(digest, _, last) => (digest, last)
                      case _                           => Unset )
                  ( _ == Relay.Start )

              gathered match
                case Blobs.Gathered.Corrupt(digest) =>
                  val reason: Text = t"the bytes sent for $digest do not have that digest"
                  session.send(rejection(1, reason))

                case Blobs.Gathered.Complete =>
                  val missing: List[Text] = store.missing(entries.map(_.digest))

                  if !missing.nil
                  then
                    val reason: Text = t"${missing.size} classpath entries were never received"
                    session.send(rejection(2, reason))
                  else
                    execute(session, store, entries, suites, arguments, maxLoad)

                case Blobs.Gathered.Lost =>
                  ()

            case _ =>
              session.send(rejection(3, t"the worker has no blob store"))

        case _ =>
          ()

    finally running() = false

  private def execute
    ( session:   Peer.Session[Relay],
      store:     Blobs.Store,
      entries:   List[Blobs.Entry],
      suites:    List[Text],
      arguments: List[Text],
      maxLoad:   Optional[Text] )
    ( using Monitor )
  :   Unit =

    // Every entry is a jar in the store: a directory was bundled into one by the controller.
    val jars: List[Classpath.Entry.Jar] =
      entries.map: entry => Classpath.Entry.Jar(store.path(entry.digest).encode)

    val classpath: LocalClasspath = LocalClasspath(jars*)
    val aborted: Atomic[Boolean] = Atomic(false)

    // The controller's `abort`, or its disappearance, ends the run at the next check.
    val watcher = async:
      def recur(): Unit = session.receive() match
        case Channel.Frame.Message(Relay.Abort) => aborted() = true
        case Channel.Frame.Closed               => aborted() = true
        case _                                  => recur()

      relent(recur())

    maxLoad.let: text => safely(text.as[Double]).let(settle(_, aborted))

    // The run is a job of this daemon's for as long as it lasts, so that it is seen on this
    // machine, where nothing shows it, and may be called off here as its controller may.
    val journalId: Text =
      Journal.start
        ( t"", session.peer.identity.hostname, RunRecord.remote, jars.map(_.path), arguments, suites,
          session.peer.identity.hostname )
        ( () => aborted() = true )

    val numbers: Map[Text, Int] =
      suites.indexed.map { (suite, ordinal) => suite -> (ordinal.n0 + 1) }.to[Map]

    val loader: Classloader = classpath.classloader(Classloader.Delegation.Preferential)
    val shared: Optional[Classloader] = if EventStream.reentrant(loader) then loader else Unset

    def recur(remaining: List[Text], failures: Int): Int = remaining match
      case _ if aborted() =>
        failures

      case suite :: tail =>
        session.send(Relay.Began(suite))
        Journal.began(journalId, suite)
        val started: Instant over Unix = now()

        // The frames go to the controller, and into this daemon's own run directory too, so
        // its MCP server can answer for the run as the controller's can.
        val number: Int = numbers(suite).or(0)
        val writer: Optional[Runs.Writer] = Runs.writer(journalId, number)

        val sink: EventStream.Sink =
          Runs.tee(writer, EventStream.Sink.forwarding(session.send(Relay.Frame(suite), _)))

        val outcome: Optional[EventStream.Outcome] =
          try
            EventStream.frames(classpath, suite, arguments, shared)
              ( sink,
                () => aborted(),
                (out, err) => session.send(Relay.Captured(suite, out, err)) )
          finally writer.let(_.close())

        val passed: Boolean = outcome match
          case EventStream.Outcome.Completed(exit) =>
            session.send(Relay.Ended(suite, Relay.completed, exit, t""))
            exit == 0

          case EventStream.Outcome.Failed(error) =>
            session.send(Relay.Ended(suite, Relay.failed, 2, error.stackTrace.show))
            false

          case EventStream.Outcome.Incompatible(_, _) =>
            // A forwarding sink rejects no fingerprint, so this cannot arise; reported as a
            // failure if it somehow does.
            session.send(Relay.Ended(suite, Relay.failed, 2, t"incompatible"))
            false

          case _ =>
            session.send(Relay.Ended(suite, Relay.legacy, 2, t""))
            false

        val events: Optional[Text] = writer match
          case _: Runs.Writer => Runs.eventsFile(number)
          case _              => Unset

        Journal.record(journalId, suite, passed, Unset, started, events, false)
        recur(tail, if passed then failures else failures + 1)

      case _ =>
        failures

    // The journal entry is completed however the run ends — including a controller that
    // vanished mid-suite, whose next `send` throws — so no run is left active in this
    // daemon's own dashboard for as long as it lives. The closing `done` and the watcher's
    // cancellation are best-effort for the same reason: the connection may already be gone.
    try
      val failures: Int = recur(suites, 0)

      val outcome: Journal.Outcome =
        if aborted() then Journal.Outcome.Aborted
        else if failures == 0 then Journal.Outcome.Passed
        else Journal.Outcome.Failed

      Journal.finish(journalId, outcome, Unset)
      safely(session.send(Relay.Done))

    catch case error: Throwable =>
      Journal.finish(journalId, Journal.Outcome.Aborted, Unset)

    finally watcher.cancel()
