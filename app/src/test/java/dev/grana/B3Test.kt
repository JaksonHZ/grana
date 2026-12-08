package dev.grana

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// Planilha montada à mão no formato .xlsx; trocar pelos cabeçalhos reais quando houver um arquivo da B3.
class B3Test {
    private fun xlsx(vararg arquivos: Pair<String, String>): ByteArray {
        val saida = ByteArrayOutputStream()
        ZipOutputStream(saida).use { z ->
            arquivos.forEach { (nome, xml) -> z.putNextEntry(ZipEntry(nome)); z.write(xml.toByteArray()); z.closeEntry() }
        }
        return saida.toByteArray()
    }

    private val ns = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private val rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

    private val planilha = xlsx(
        "xl/workbook.xml" to """<workbook xmlns="$ns" xmlns:r="$rel"><sheets>
            <sheet name="Tesouro Direto" sheetId="1" r:id="rId1"/><sheet name="Renda Fixa" sheetId="2" r:id="rId2"/>
            <sheet name="Capa" sheetId="3" r:id="rId3"/></sheets></workbook>""",
        "xl/_rels/workbook.xml.rels" to """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Target="/xl/worksheets/sheet2.xml"/>
            <Relationship Id="rId3" Target="worksheets/sheet3.xml"/></Relationships>""",
        "xl/sharedStrings.xml" to """<sst xmlns="$ns"><si><t>Produto</t></si><si><t>Instituição</t></si><si><t>Valor Atualizado</t></si>
            <si><r><t>Tesouro Selic </t></r><r><t>2029</t></r></si><si><t>XP INVESTIMENTOS</t></si></sst>""",
        // Linha de total no fim, sem produto: não pode virar ativo.
        "xl/worksheets/sheet1.xml" to """<worksheet xmlns="$ns"><sheetData>
            <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="D1" t="s"><v>2</v></c></row>
            <row r="2"><c r="A2" t="s"><v>3</v></c><c r="B2" t="s"><v>4</v></c><c r="D2"><v>10234.56</v></c></row>
            <row r="3"><c r="D3"><v>10234.56</v></c></row></sheetData></worksheet>""",
        // Prefixo x: e texto inline; o valor da curva vem como texto em reais.
        "xl/worksheets/sheet2.xml" to """<x:worksheet xmlns:x="$ns"><x:sheetData>
            <x:row r="2"><x:c r="A2" t="inlineStr"><x:is><x:t>Produto</x:t></x:is></x:c><x:c r="B2" t="inlineStr"><x:is><x:t>Instituição</x:t></x:is></x:c>
              <x:c r="C2" t="inlineStr"><x:is><x:t>Valor Atualizado MTM</x:t></x:is></x:c><x:c r="D2" t="inlineStr"><x:is><x:t>Valor Atualizado CURVA</x:t></x:is></x:c></x:row>
            <x:row r="3"><x:c r="A3" t="inlineStr"><x:is><x:t>CDB - BANCO X</x:t></x:is></x:c><x:c r="B3" t="inlineStr"><x:is><x:t>RICO</x:t></x:is></x:c>
              <x:c r="C3"><x:v>5000</x:v></x:c><x:c r="D3" t="str"><x:v>R$ 5.123,45</x:v></x:c></x:row>
            </x:sheetData></x:worksheet>""",
        "xl/worksheets/sheet3.xml" to """<worksheet xmlns="$ns"><sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>Posição consolidada</t></is></c></row></sheetData></worksheet>""",
    )

    @Test fun leAtivosDeTodasAsAbas() {
        val l = ativosB3(lerXlsx(planilha))
        assertEquals(
            listOf(
                Ativo("Tesouro Direto", "Tesouro Selic 2029", "XP INVESTIMENTOS", 10234.56),
                Ativo("Renda Fixa", "CDB - BANCO X", "RICO", 5123.45),
            ),
            l.ativos,
        )
    }

    @Test fun abaSemProdutoSoEntraNoDiagnostico() {
        val l = ativosB3(lerXlsx(planilha))
        assertEquals(listOf("Posição consolidada"), l.cabecalhos["Capa"])
        assertTrue(l.ativos.none { it.classe == "Capa" })
    }

    private fun inline(r: String, vararg celulas: String) = """<row>${celulas.withIndex().joinToString("") { (i, v) ->
        """<c r="${'A' + i}$r" t="inlineStr"><is><t>$v</t></is></c>"""
    }}</row>"""

    private fun umaAba(nome: String, vararg linhas: String) = xlsx(
        "xl/workbook.xml" to """<workbook xmlns="$ns" xmlns:r="$rel"><sheets><sheet name="$nome" sheetId="1" r:id="rId1"/></sheets></workbook>""",
        "xl/_rels/workbook.xml.rels" to """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>""",
        "xl/worksheets/sheet1.xml" to """<worksheet xmlns="$ns"><sheetData>${linhas.joinToString("")}</sheetData></worksheet>""",
    )

    @Test fun acoesTrazemCodigoEQuantidade() {
        val abas = lerXlsx(umaAba(
            "Acoes",
            inline("1", "Produto", "Instituição", "Código de Negociação", "Quantidade", "Preço de Fechamento", "Valor Atualizado"),
            inline("2", "PETR4 - PETROLEO BRASILEIRO S.A. PETROBRAS", "XP", "PETR4", "120", "44,70", "5.364,00"),
            inline("3", "ITSA4F - ITAUSA S.A.", "XP", "", "7", "10,00", "70,00"),
        ))
        assertEquals(listOf("PETR4" to 120.0, "ITSA4" to 7.0), ativosB3(abas).ativos.map { it.codigo to it.quantidade })
        assertEquals(null, movimentacaoB3(abas))
    }

    @Test fun leMovimentacao() {
        val l = movimentacaoB3(lerXlsx(umaAba(
            "Movimentação",
            inline("1", "Entrada/Saída", "Data", "Movimentação", "Produto", "Instituição", "Quantidade", "Preço unitário", "Valor da Operação"),
            inline("2", "Credito", "20/08/2026", "Juros Sobre Capital Próprio", "PETR4 - PETROLEO BRASILEIRO S.A. PETROBRAS", "XP", "120", "0,82", "98,40"),
            inline("3", "Debito", "03/02/2026", "Transferência - Liquidação", "PETR4 - PETROLEO BRASILEIRO S.A. PETROBRAS", "XP", "10", "35,00", "350,00"),
            inline("4", "Credito", "-", "linha sem data", "", "", "", "", ""),
        )))!!
        assertEquals(2, l.size)
        assertEquals(Lancamento(LocalDate.of(2026, 8, 20), true, "Juros Sobre Capital Próprio", "PETR4 - PETROLEO BRASILEIRO S.A. PETROBRAS", "XP", 120.0, 0.82, 98.40), l[0])
        assertEquals("PETR4", l[1].codigo)
        assertEquals(false, l[1].entrada)
    }

    @Test fun movimentacaoNovaSubstituiOPeriodoDela() {
        val dir = createTempDir()
        fun lanc(d: Int, v: Double) = Lancamento(LocalDate.of(2026, 1, d), true, "Dividendo", "PETR4", "XP", 1.0, v, v)
        gravarLancamentos(dir, listOf(lanc(5, 1.0), lanc(10, 2.0), lanc(20, 3.0)))
        // O extrato novo cobre do dia 10 ao 15 e traz duas linhas iguais: as duas ficam.
        gravarLancamentos(dir, listOf(lanc(10, 7.0), lanc(15, 8.0), lanc(15, 8.0)))
        assertEquals(listOf(1.0, 7.0, 8.0, 8.0, 3.0), lerLancamentos(dir).map { it.valor })
        dir.deleteRecursively()
    }

    @Test fun dataNoNomeDoArquivo() {
        assertEquals(LocalDate.of(2026, 10, 31), dataDoArquivo("posicao-2026-10-31-10-20-33.xlsx"))
        assertEquals(null, dataDoArquivo("planilha.xlsx"))
    }
}
