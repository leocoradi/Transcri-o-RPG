package rolou.dados

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** O aparelho não deixou gravar, quase sempre por falta de espaço. */
class DiscoRecusou(causa: IOException) : IOException(causa)

// A tela lê o diário enquanto um envio escreve nele: sem revezar, a leitura tomaria uma linha em andamento por linha quebrada.
private val vez = Any()

/** Lista que só cresce, uma linha por passo já pronto. Linha pela metade (o app morreu escrevendo) é descartada. */
internal class Diario(private val arquivo: File) {
    fun linhas(): List<String> = synchronized(vez) {
        if (!arquivo.exists()) return emptyList()
        val inteiro = arquivo.readText()
        val bom = inteiro.substring(0, inteiro.lastIndexOf('\n') + 1)
        if (bom.length < inteiro.length) arquivo.writeText(bom)
        return bom.lines().filter { it.isNotEmpty() }
    }

    fun anota(linha: String) = synchronized(vez) {
        try { FileOutputStream(arquivo, true).use { it.write((linha + "\n").toByteArray()); it.fd.sync() } } catch (e: IOException) { throw DiscoRecusou(e) }
    }

    fun apaga() { arquivo.delete() }
}
