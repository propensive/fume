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

import java.lang.management as jlm

import soundness.*

import pyrocosm.{Activity, Inline, Status}
import textMetrics.uniformMetric

// The load gate: `--max-load` holds a run back until the machine is quiet enough to measure
// on. Benchmarks and stress tests are the reason it exists — a timing taken while a compile
// is still finishing is not a timing of anything — but the gate is deliberately indifferent
// to the selection: asking for it is what turns it on.
//
// The system load average is a UNIX notion of "how many processes wanted to run", averaged
// over the last minute, so it is SLOW: it decays with a 60-second time constant, and a
// machine that has just gone idle still reports the work it was doing. That is exactly the
// property wanted here — the gate waits out the tail of the previous job — but it also means
// the gauge moves in slow, smooth steps rather than tracking the instantaneous CPU load.
object Load:
  // The 1-minute load average, or `Unset` where the platform does not keep one:
  // `getSystemLoadAverage` answers a negative number then, as it always does on Windows.
  def average: Optional[Double] =
    val value: Double = jlm.ManagementFactory.getOperatingSystemMXBean.nn.getSystemLoadAverage
    if value < 0.0 then Unset else value

  // Two decimal places: a load average is a bare number, never scaled or suffixed.
  def show(load: Double): Text =
    val hundredths: Long = (load*100.0).toLong
    t"${hundredths/100}.${(hundredths%100).show.pad(2, Rtl, '0')}"

  // How far the load has fallen from where the wait began towards the target, as a fraction:
  // nothing when the wait begins and all of it when the target is reached. The scale is
  // logarithmic because load averages are: the fall from 8 to 4 matters as much as the fall
  // from 1 to 0.5, and a linear gauge would spend most of a long wait almost full.
  def nearness(initial: Double, load: Double, target: Double): Double =
    if load <= target || initial <= target then 1.0
    else if load >= initial then 0.0
    else ((ln(initial).double - ln(load).double)/(ln(initial).double - ln(target).double))

  // The wait as the run's display shows it, in place of its progress.
  def waiting(initial: Double, load: Double, target: Double): Activity =
    val caption: Text = t"load average ${show(load)}; waiting for it to fall below ${show(target)}"
    Activity(t"progress", Inline.text(caption), Status.Fraction(nearness(initial, load, target)))

  // Polls until the load average falls below `target`, or the run is interrupted. The wait is
  // announced and its end reported, in two lines on standard error, which is where progress
  // is said; and where the run has a display, for the dashboard, the wait is its gauge, as the
  // run's progress is once it begins.
  //
  // Polling is every fifth of a second: more often than the kernel recomputes the average
  // (every five seconds or so on Linux and macOS alike), but it costs nothing, and it keeps
  // an interrupt responsive, since the watch is only asked between polls.
  //
  // `0.2*Second`, NOT a bare `0.2` or `200L`: `snooze`'s `Long` overload is in NANOSECONDS,
  // so `snooze(200L)` would spin.
  def settle
    ( target: Double, display: Optional[Display], watch: pyrocosm.Attend.Watch )
    ( using Stdio, Monitor, Environment )
  :   Unit =

    def say(message: Text): Unit = Narration.announce(message)

    average.lay(say(t"this platform reports no load average; not waiting")): initial =>
      if initial < target then say(t"load average is ${show(initial)}; starting") else
        say(t"waiting for the load average to fall below ${show(target)}")

        def recur(): Unit = average.let: load =>
          display.let(_.hold(waiting(initial, load, target)))

          if load >= target && !watch.interrupted then
            snooze(0.2*Second)
            recur()

        // The run's own progress comes back however the wait ends.
        try recur() finally display.let(_.hold(Unset))

        average.let: load =>
          if watch.interrupted then say(t"interrupted while waiting for the load to fall")
          else say(t"load average is ${show(load)}; starting")
