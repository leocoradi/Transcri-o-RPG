package rolou

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

val PT_BR: Locale = Locale.forLanguageTag("pt-BR")

/** 1:12:40 */
fun hms(segundos: Double): String = segundos.toLong().let { "%d:%02d:%02d".format(PT_BR, it / 3600, it / 60 % 60, it % 60) }

/** 3 h 42 min, 42 min ou 35 s */
fun duracao(segundos: Double): String = segundos.toLong().let {
    when {
        it >= 3600 -> "${it / 3600} h" + if (it / 60 % 60 > 0) " ${it / 60 % 60} min" else ""
        it >= 60 -> "${it / 60} min"
        else -> "$it s"
    }
}

/** O mesmo que [hms] por extenso, para o leitor de tela não ler "um dois-pontos doze". */
fun hmsFalado(segundos: Double): String = segundos.toLong().let { s ->
    listOf(quantos(s / 3600, "hora", "horas"), quantos(s / 60 % 60, "minuto", "minutos"), quantos(s % 60, "segundo", "segundos"))
        .filter { !it.startsWith("0 ") }.joinToString(" ").ifEmpty { "0 segundos" }
}

fun quantos(n: Number, um: String, varios: String) = "$n ${if (n.toLong() == 1L) um else varios}"

fun porcento(fracao: Double): String = "${(fracao * 100).roundToInt()}%"

/** 12 de dezembro, com o ano quando não é o atual. */
fun data(milissegundos: Long, hoje: LocalDate = LocalDate.now()): String {
    val d = Instant.ofEpochMilli(milissegundos).atZone(ZoneId.systemDefault()).toLocalDate()
    return d.format(DateTimeFormatter.ofPattern(if (d.year == hoje.year) "d 'de' MMMM" else "d 'de' MMMM 'de' yyyy", PT_BR))
}

/** Bytes em MB ou GB, com vírgula. */
fun tamanho(bytes: Long): String = if (bytes < 950_000_000) "${(bytes + 500_000) / 1_000_000} MB" else "%.1f GB".format(PT_BR, bytes / 1e9)

/** US$ 0,04. Abaixo de um centavo não vale a pena dizer quanto. */
fun dolar(valor: Double): String = if (valor < 0.01) "menos de US$ 0,01" else "US$ %.2f".format(PT_BR, valor)
