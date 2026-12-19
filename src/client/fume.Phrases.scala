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

// Fume's own words on its dashboard, in each language its interface is written in: what it
// says around a run's report — the list of runs, how each stands, when it started — as distinct
// from the report, which is laid out once for the terminal and every reader alike, and is in
// English. Each is read under the reader's `Locale`, as `Phrases.runs()`.
//
// No `Locale` is in scope here, and none should be: `|` on a `Polyglot` picks one language at
// once where it finds one.
object Phrases:
  import pyrocosm.Tongue.{it, pt, ru, zh, ja}

  // The languages Fume's interface is written in: those Pyrocosm's is, which are the languages
  // Soundness's documentation is translated into.
  type Spoken = en & fr & de & es & it & pt & pl & ru & zh & ja & tr & id & ko
  type Phrase = Polyglot[Text, Spoken]

  // Turkish, Indonesian and Korean, as `pyrocosm.Tongue` has Italian and the rest, until the
  // Pyrocosm this is built against has them too.
  object tr extends cosmopolite.Language(t"tr") { type Code = tr }
  trait tr

  object id extends cosmopolite.Language(t"id") { type Code = id }
  trait id

  object ko extends cosmopolite.Language(t"ko") { type Code = ko }
  trait ko

  private val tongues: List[cosmopolite.Language { type Code >: Spoken }] =
    List(en, fr, de, es, it, pt, pl, ru, zh, ja, tr, id, ko)

  val spoken: List[Text] = tongues.map(_.code)

  val english: Locale[Spoken] = Locale(en)

  // The locale Fume's words are read in, for a language a reader would have: its own, where
  // Fume has words for it, as `fr` for `fr-CA`; English otherwise.
  def locale(tongue: Optional[Text]): Locale[Spoken] =
    val code: Text = tongue.let(_.cut(t"-").head).let(_.lower).or(t"en")
    Locale(tongues.seek(_.code == code).or(en))

  // The panel of runs, and what stands in a panel with nothing to show.
  val runs: Phrase =
    en(t"Runs") | fr(t"Exécutions") | de(t"Läufe") | es(t"Ejecuciones") | it(t"Esecuzioni") |
      pt(t"Execuções") | pl(t"Uruchomienia") | ru(t"Запуски") | zh(t"运行") | ja(t"実行") |
      tr(t"Çalıştırmalar") | id(t"Eksekusi") | ko(t"실행")

  val noRuns: Phrase =
    en(t"No runs yet.") | fr(t"Aucune exécution pour l'instant.") | de(t"Noch keine Läufe.") |
      es(t"Aún no hay ejecuciones.") | it(t"Ancora nessuna esecuzione.") |
      pt(t"Ainda não há execuções.") | pl(t"Nie ma jeszcze uruchomień.") |
      ru(t"Запусков пока нет.") | zh(t"暂无运行。") | ja(t"実行はまだありません。") | tr(t"Henüz çalıştırma yok.") |
      id(t"Belum ada eksekusi.") | ko(t"아직 실행이 없습니다.")

  val selectRun: Phrase =
    en(t"Select a run.") | fr(t"Sélectionnez une exécution.") | de(t"Wählen Sie einen Lauf.") |
      es(t"Seleccione una ejecución.") | it(t"Seleziona un'esecuzione.") |
      pt(t"Selecione uma execução.") | pl(t"Wybierz uruchomienie.") | ru(t"Выберите запуск.") |
      zh(t"请选择一次运行。") | ja(t"実行を選択してください。") | tr(t"Bir çalıştırma seçin.") |
      id(t"Pilih sebuah eksekusi.") | ko(t"실행을 선택하세요.")

  val nothingRecorded: Phrase =
    en(t"Nothing recorded yet.") | fr(t"Rien n'a encore été enregistré.") |
      de(t"Noch nichts aufgezeichnet.") | es(t"Aún no se ha registrado nada.") |
      it(t"Ancora nulla di registrato.") | pt(t"Nada registrado ainda.") |
      pl(t"Nic jeszcze nie zarejestrowano.") | ru(t"Пока ничего не записано.") | zh(t"尚无记录。") |
      ja(t"まだ何も記録されていません。") | tr(t"Henüz bir şey kaydedilmedi.") | id(t"Belum ada yang tercatat.") |
      ko(t"아직 기록된 것이 없습니다.")

  // When a run started, within the hour.
  val justNow: Phrase =
    en(t"just now") | fr(t"à l'instant") | de(t"gerade eben") | es(t"ahora mismo") |
      it(t"proprio ora") | pt(t"agora mesmo") | pl(t"przed chwilą") | ru(t"только что") |
      zh(t"刚刚") | ja(t"たった今") | tr(t"az önce") | id(t"baru saja") | ko(t"방금")

  val minuteAgo: Phrase =
    en(t"1 minute ago") | fr(t"il y a 1 minute") | de(t"vor 1 Minute") | es(t"hace 1 minuto") |
      it(t"1 minuto fa") | pt(t"há 1 minuto") | pl(t"1 minutę temu") | ru(t"1 минуту назад") |
      zh(t"1 分钟前") | ja(t"1 分前") | tr(t"1 dakika önce") | id(t"1 menit yang lalu") | ko(t"1분 전")

  def minutesAgo(count: Text): Phrase =
    en(t"$count minutes ago") | fr(t"il y a $count minutes") | de(t"vor $count Minuten") |
      es(t"hace $count minutos") | it(t"$count minuti fa") | pt(t"há $count minutos") |
      pl(t"$count min temu") | ru(t"$count мин назад") | zh(t"$count 分钟前") | ja(t"$count 分前") |
      tr(t"$count dakika önce") | id(t"$count menit yang lalu") | ko(t"${count}분 전")

  // How a run stands.
  val running: Phrase =
    en(t"running") | fr(t"en cours") | de(t"läuft") | es(t"en curso") | it(t"in corso") |
      pt(t"em execução") | pl(t"w toku") | ru(t"выполняется") | zh(t"运行中") | ja(t"実行中") |
      tr(t"çalışıyor") | id(t"berjalan") | ko(t"실행 중")

  val passed: Phrase =
    en(t"passed") | fr(t"réussi") | de(t"bestanden") | es(t"superado") | it(t"superato") |
      pt(t"aprovado") | pl(t"zaliczono") | ru(t"пройдено") | zh(t"通过") | ja(t"成功") |
      tr(t"başarılı") | id(t"lulus") | ko(t"통과")

  val failed: Phrase =
    en(t"failed") | fr(t"échoué") | de(t"fehlgeschlagen") | es(t"fallido") | it(t"fallito") |
      pt(t"falhou") | pl(t"niepowodzenie") | ru(t"провалено") | zh(t"失败") | ja(t"失敗") |
      tr(t"başarısız") | id(t"gagal") | ko(t"실패")

  val aborted: Phrase =
    en(t"aborted") | fr(t"interrompu") | de(t"abgebrochen") | es(t"interrumpido") |
      it(t"interrotto") | pt(t"interrompido") | pl(t"przerwano") | ru(t"прервано") | zh(t"已中止") |
      ja(t"中断") | tr(t"durduruldu") | id(t"dibatalkan") | ko(t"중단됨")

  val starting: Phrase =
    en(t"starting") | fr(t"démarrage") | de(t"startet") | es(t"iniciando") | it(t"avvio") |
      pt(t"iniciando") | pl(t"uruchamianie") | ru(t"запускается") | zh(t"正在启动") | ja(t"開始中") |
      tr(t"başlatılıyor") | id(t"memulai") | ko(t"시작 중")

  // A run's tests, in the note beneath its name: all of them passed, or some of them failed.
  def passedCount(count: Text): Phrase =
    en(t"$count passed") | fr(t"$count réussis") | de(t"$count bestanden") |
      es(t"$count superados") | it(t"$count superati") | pt(t"$count aprovados") |
      pl(t"zaliczono: $count") | ru(t"пройдено: $count") | zh(t"$count 个通过") | ja(t"$count 件成功") |
      tr(t"$count başarılı") | id(t"$count lulus") | ko(t"${count}개 통과")

  def failedOf(failed: Text, total: Text): Phrase =
    en(t"$failed of $total failed") | fr(t"$failed sur $total ont échoué") |
      de(t"$failed von $total fehlgeschlagen") | es(t"$failed de $total fallidos") |
      it(t"$failed su $total falliti") | pt(t"$failed de $total falharam") |
      pl(t"niepowodzenia: $failed z $total") | ru(t"провалено: $failed из $total") |
      zh(t"$total 个中有 $failed 个失败") | ja(t"$total 件中 $failed 件失敗") |
      tr(t"$total testten $failed tanesi başarısız") | id(t"$failed dari $total gagal") |
      ko(t"${total}개 중 ${failed}개 실패")

  // The totals which open a finished run's report.
  def tally(passed: Text, failed: Text): Phrase =
    en(t"$passed passed, $failed failed") | fr(t"$passed réussis, $failed échoués") |
      de(t"$passed bestanden, $failed fehlgeschlagen") |
      es(t"$passed superados, $failed fallidos") | it(t"$passed superati, $failed falliti") |
      pt(t"$passed aprovados, $failed falharam") |
      pl(t"zaliczono: $passed, niepowodzenia: $failed") |
      ru(t"пройдено: $passed, провалено: $failed") | zh(t"$passed 个通过，$failed 个失败") |
      ja(t"$passed 件成功、$failed 件失敗") | tr(t"$passed başarılı, $failed başarısız") |
      id(t"$passed lulus, $failed gagal") | ko(t"${passed}개 통과, ${failed}개 실패")

  // The machine whose fume sent a run here, and the machine a run ran on.
  def forClient(client: Text): Phrase =
    en(t"for $client") | fr(t"pour $client") | de(t"für $client") | es(t"para $client") |
      it(t"per $client") | pt(t"para $client") | pl(t"dla $client") | ru(t"для $client") |
      zh(t"代 $client 运行") | ja(t"$client の依頼") | tr(t"$client için") | id(t"untuk $client") |
      ko(t"${client}의 요청")

  def onMachine(machine: Text): Phrase =
    en(t"on $machine") | fr(t"sur $machine") | de(t"auf $machine") | es(t"en $machine") |
      it(t"su $machine") | pt(t"em $machine") | pl(t"na $machine") | ru(t"на $machine") |
      zh(t"在 $machine 上") | ja(t"$machine 上") | tr(t"$machine üzerinde") | id(t"di $machine") |
      ko(t"${machine}에서")
