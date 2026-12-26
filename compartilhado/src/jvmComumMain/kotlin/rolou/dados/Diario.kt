package rolou.dados

import java.io.File
import java.io.FileOutputStream

/** Lista que só cresce, uma linha por passo já pronto. Linha pela metade (o app morreu escrevendo) é descartada. */
internal class Diario(private val arquivo: File) {
    fun linhas(): List<String> {
        if (!arquivo.exists()) return emptyList()
        val inteiro = arquivo.readText()
        val bom = inteiro.substring(0, inteiro.lastIndexOf('\n') + 1)
        if (bom.length < inteiro.length) arquivo.writeText(bom)
        return bom.lines().filter { it.isNotEmpty() }
    }

    fun anota(linha: String) = FileOutputStream(arquivo, true).use { it.write((linha + "\n").toByteArray()); it.fd.sync() }
    fun apaga() { arquivo.delete() }
}
