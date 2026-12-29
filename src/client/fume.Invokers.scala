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

// Who or what launched a run, as the word its record carries. Who ran the `fume` command is
// Pyrocosm's to say (`pyrocosm.Invoker`): an agent, when its environment says so, a GitHub
// Actions workflow, or otherwise a human. Two more words are Fume's own, for a run no command
// of this machine's launched: `remote`, when this daemon is a worker running a selection sent
// to it by another fume, and `mcp`, when the run was launched through the daemon's MCP server.
// The word is recorded on every run in the journal, and is the one its job has in the daemon's
// registry of jobs, so the dashboard and the swarm can mark the runs an agent launched.
object Invokers:
  val all: List[Text] =
    List
      ( RunRecord.human, RunRecord.claude, RunRecord.codex, RunRecord.githubActions,
        RunRecord.remote, RunRecord.mcp )

  // The word for the invoker of the current invocation.
  def detect(using Environment): Text = pyrocosm.Invoker.detect.word

  // The word a record names; one no fume wrote is read as a human's.
  def of(word: Text): Text = if all.has(word) then word else RunRecord.human

  // The invoker named in words, where its icon cannot be shown.
  def name(word: Text): Text = of(word) match
    case RunRecord.claude        => t"Claude"
    case RunRecord.codex         => t"Codex"
    case RunRecord.githubActions => t"GitHub Actions"
    case RunRecord.remote        => t"another fume"
    case RunRecord.mcp           => t"an MCP client"
    case _                       => t"a human"

  // The basename of the invoker's icon among the client's `fume/` resources; a human and a
  // workflow have none, and a remote controller is named in words.
  def icon(word: Text): Optional[Text] = of(word) match
    case RunRecord.claude => t"claude"
    case RunRecord.codex  => t"codex"
    case RunRecord.mcp    => t"mcp"
    case _                => Unset

  // The icon itself, as the SVG which draws it, for a page to draw inline: a page given a
  // path instead would ask the dashboard for it, which answers beneath the prefix every tool's
  // front-end has (`/fume`), where a path of fume's own is never found.
  def drawing(word: Text): Optional[Text] = icon(word).let(drawn(_))

  extension (invoker: pyrocosm.Invoker)
    // The word a run's record carries.
    def word: Text = invoker match
      case pyrocosm.Invoker.Human         => RunRecord.human
      case pyrocosm.Invoker.Claude        => RunRecord.claude
      case pyrocosm.Invoker.Codex         => RunRecord.codex
      case pyrocosm.Invoker.GithubActions => RunRecord.githubActions

    // An agent's icon, as the SVG which draws it.
    def drawing: Optional[Text] = Invokers.drawing(invoker.word)

  private val mutex: Mutex = Mutex()

  // The icons read so far, by basename.
  private val drawings: Registry.Shared[Text, Text] = Registry.Shared()

  // An icon's SVG, from the client jar's `fume/` resources (the build puts `res/` on the
  // classpath), read once: through the thread-context classloader, since under Burdock fume's
  // own classes live in the launcher's sibling loader, which the system loader cannot see.
  // One which could not be read is not remembered so, and is asked for again.
  private def drawn(icon: Text): Optional[Text] =
    mutex:
      drawings(_.probe(icon, Unset)).or:
        pyrocosm.Resources.text(t"fume/$icon.svg").let: svg =>
          drawings(_.put(icon, svg))
          svg
