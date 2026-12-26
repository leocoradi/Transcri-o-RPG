package rolou.dados

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile

/** O aparelho não deixou gravar, quase sempre por falta de espaço. */
class DiscoRecusou(causa: IOException) : IOException(causa)

// A tela lê o diário enquanto um envio escreve nele: sem revezar, a leitura tomaria uma linha em andamento por linha quebrada.
private val vez = Any()

/** Lista que só cresce, uma linha por passo já pronto. Linha pela metade (o app morreu escrevendo) é descartada. */
internal class Diario(private val arquivo: File) {
    fun linhas(): List<String> = synchronized(vez) {
        if (!arquivo.exists()) return emptyList()
        val tudo = arquivo.readBytes()
        val bom = tudo.lastIndexOf('\n'.code.toByte()) + 1
        // Corta no lugar: reescrever com o disco cheio perderia também as linhas prontas.
        if (bom < tudo.size) RandomAccessFile(arquivo, "rw").use { it.setLength(bom.toLong()) }
        return String(tudo, 0, bom).lines().filter { it.isNotEmpty() }
    }

    fun anota(linha: String) = synchronized(vez) {
        try { FileOutputStream(arquivo, true).use { it.write((linha + "\n").toByteArray()); it.fd.sync() } } catch (e: IOException) { throw DiscoRecusou(e) }
    }

    fun apaga() { arquivo.delete() }
}
