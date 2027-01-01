package io.github.yure_ks.kscash.servidor;

import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.Credito;
import io.github.yure_ks.kscash.api.Estorno;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Indicadores;
import io.github.yure_ks.kscash.api.Movimento;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resposta;
import io.github.yure_ks.kscash.api.Resultado;
import io.github.yure_ks.kscash.api.SituacaoCobranca;
import io.github.yure_ks.kscash.api.TipoMovimento;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.RegrasEconomia;
import io.github.yure_ks.kscash.nucleo.Relogio;
import io.github.yure_ks.kscash.nucleo.Vigia;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class PersistenciaTest {
    @Rule
    public final TemporaryFolder pastas = new TemporaryFolder();

    private long tick;
    private final IdConta ana = IdConta.jogador(new UUID(1, 1));
    private final IdConta bia = IdConta.jogador(new UUID(1, 2));

    private Persistencia abrir(Path pasta) {
        Economia economia = new Economia(RegrasEconomia.padrao().comSaldoInicial(10_000), () -> tick, Vigia.NENHUM);
        Persistencia persistencia = new Persistencia(economia, new Armazenamento(pasta));
        persistencia.carregar();
        return persistencia;
    }

    private Path pasta() {
        return pastas.getRoot().toPath().resolve("kscash");
    }

    private long saldo(Persistencia p, IdConta conta) {
        return p.economia().saldo(conta).orElseThrow();
    }

    private static Pedido pedido(String id) {
        return new Pedido("loja", id);
    }

    /** Cria duas contas e algumas operações, e grava. */
    private Persistencia comDados() throws IOException {
        Persistencia p = abrir(pasta());
        p.economia().registrarJogador(ana, "Ana");
        p.economia().registrarJogador(bia, "Bia");
        p.salvar();
        return p;
    }

    private void passarDias(long dias) {
        tick += dias * Relogio.TICKS_POR_DIA;
    }

    @Test
    public void registroDeAdministracaoSoAcrescenta() throws IOException {
        Armazenamento armazenamento = new Armazenamento(pasta());
        armazenamento.anotarAdministracao("Yure", "kscash adicionar Ana 50", true);
        armazenamento.anotarAdministracao("Yure", "kscash restaurar 1", false);

        List<String> linhas = Files.readAllLines(pasta().resolve("administracao.log"));
        assertEquals(2, linhas.size());
        assertTrue(linhas.get(0).endsWith("| Yure | /kscash adicionar Ana 50 | feito"));
        assertTrue(linhas.get(1).endsWith("| Yure | /kscash restaurar 1 | recusado"));
    }

    @Test
    public void mundoNovoComecaVazio() throws IOException {
        Persistencia p = abrir(pasta());
        p.salvar();
        assertFalse(Files.exists(pasta().resolve("economia.json")));
        assertTrue(p.economia().motivoDoBloqueio().isEmpty());
    }

    @Test
    public void reabrirOMundoMantemTudo() throws IOException {
        Persistencia antes = comDados();
        Economia e = antes.economia();
        Cobranca compra = new Cobranca(pedido("compra-1"), ana, 2_000, null, "Carro");
        Resposta paga = e.cobrar(compra);
        Credito salario = new Credito(pedido("salario-1"), bia, 990_000, "Salário");
        assertTrue(e.creditar(salario).sucesso());
        UUID pendente = e.criarCobranca(
                new Cobranca(pedido("remota-1"), ana, 300, bia, "Aluguel")).id();
        assertTrue(e.estornar(new Estorno(pedido("estorno-1"), paga.id(), 500, "x")).sucesso());
        antes.salvar();

        Persistencia depois = abrir(pasta());
        Economia d = depois.economia();
        assertTrue(d.conferir());
        assertEquals(8_500, saldo(depois, ana));
        assertEquals(1_000_000, saldo(depois, bia));
        assertEquals(e.historico(ana, 50), d.historico(ana, 50));
        assertEquals(e.indicadoresDeHoje(), d.indicadoresDeHoje());
        assertEquals(ana, d.procurarPorNome("ANA").orElseThrow());

        // Pedidos já atendidos continuam reconhecidos depois de reabrir.
        assertEquals(paga, d.cobrar(compra));
        assertTrue(d.creditar(salario).sucesso());
        assertEquals(8_500, saldo(depois, ana));
        assertEquals(1_000_000, saldo(depois, bia));
        assertEquals(Resultado.PEDIDO_CONFLITANTE,
                d.cobrar(new Cobranca(pedido("compra-1"), ana, 1, null, "Carro")).resultado());
        // O limite diário do mod também.
        assertEquals(Resultado.LIMITE_EXCEDIDO,
                d.creditar(new Credito(pedido("salario-2"), bia, 10_001, "x")).resultado());
        // E o teto do estorno e a cobrança pendente.
        assertEquals(Resultado.LIMITE_EXCEDIDO,
                d.estornar(new Estorno(pedido("e2"), paga.id(), 1_501, "x")).resultado());
        assertTrue(d.aprovarCobranca(ana, pendente).sucesso());
        assertEquals(8_200, saldo(depois, ana));
    }

    @Test
    public void historicoMensalNaoRepeteTransacoes() throws IOException {
        Persistencia p = comDados();
        p.economia().ajustar(ana, 100, "dono", "x");
        p.salvar();
        p.salvar();
        p.economia().ajustar(ana, 100, "dono", "x");
        p.salvar();
        try (Stream<Path> meses = Files.list(pasta().resolve("historico"))) {
            List<String> linhas = Files.readAllLines(meses.findFirst().orElseThrow());
            assertEquals(4, linhas.size());
            assertTrue(linhas.get(0).contains("SALDO_INICIAL"));
        }
    }

    @Test
    public void historicoComProblemaNaoImpedeDeGravarOsSaldos() throws IOException {
        Persistencia p = comDados();
        Path historico = pasta().resolve("historico");
        Path guardado = pasta().resolve("historico-guardado");
        // Um arquivo no lugar da pasta faz o registro do histórico falhar.
        Files.move(historico, guardado);
        Files.writeString(historico, "x");
        p.economia().ajustar(ana, 100, "dono", "x");
        assertThrows(IOException.class, p::salvar);
        assertEquals(10_100, saldo(abrir(pasta()), ana));
        // Resolvido o problema, a linha que faltava é registrada.
        Files.delete(historico);
        Files.move(guardado, historico);
        p.salvar();
        try (Stream<Path> meses = Files.list(historico)) {
            assertEquals(3, Files.readAllLines(meses.findFirst().orElseThrow()).size());
        }
    }

    @Test
    public void guardaNoMaximoCincoCopias() throws IOException {
        Persistencia p = comDados();
        for (int i = 0; i < 9; i++) {
            p.economia().ajustar(ana, 100, "dono", "x");
            p.salvar();
        }
        List<Armazenamento.Copia> copias = p.copias();
        assertEquals(5, copias.size());
        assertTrue(copias.stream().allMatch(c -> c.problema() == null));
        try (Stream<Path> arquivos = Files.list(pasta().resolve("copias"))) {
            assertEquals(5, arquivos.count());
        }
    }

    @Test
    public void arquivoDanificadoBloqueiaENaoEApagado() throws IOException {
        Persistencia p = comDados();
        p.economia().ajustar(ana, 500, "dono", "x");
        p.salvar();
        Path arquivo = pasta().resolve("economia.json");
        String estragos = "{\"versao\":1,\"dados\":{\"contas\":[";
        for (String estrago : new String[]{estragos, "", "\0\0\0\0", "{}",
                "{\"versao\":99,\"dados\":{}}"}) {
            Files.writeString(arquivo, estrago);
            Persistencia ruim = abrir(pasta());
            assertTrue("aceitou: " + estrago, ruim.economia().motivoDoBloqueio().isPresent());
            assertFalse(ruim.economia().registrarJogador(ana, "Ana"));
            assertEquals(Resultado.BLOQUEADO,
                    ruim.economia().ajustar(ana, 1, "dono", "x").resultado());
            ruim.salvar();
            assertEquals(estrago, Files.readString(arquivo));
        }
    }

    @Test
    public void saldoAdulteradoNoArquivoBloqueia() throws IOException {
        comDados();
        Path arquivo = pasta().resolve("economia.json");
        Files.writeString(arquivo, Files.readString(arquivo)
                .replaceFirst("\"saldo\":10000", "\"saldo\":99999"));
        Persistencia p = abrir(pasta());
        assertTrue(p.economia().motivoDoBloqueio().orElseThrow().contains("não fecham"));
    }

    @Test
    public void restaurarCopiaDesbloqueia() throws IOException {
        Persistencia p = comDados();
        p.economia().ajustar(ana, 500, "dono", "x");
        p.salvar();
        assertEquals("a economia não está bloqueada", p.restaurar(1));

        Files.writeString(pasta().resolve("economia.json"), "lixo");
        Persistencia ruim = abrir(pasta());
        assertNotNull(ruim.restaurar(5));
        assertNull(ruim.restaurar(1));
        assertTrue(ruim.economia().motivoDoBloqueio().isEmpty());
        assertEquals(10_000, saldo(ruim, ana));
        assertEquals(10_000, saldo(abrir(pasta()), ana));
        try (Stream<Path> arquivos = Files.list(pasta())) {
            assertTrue(arquivos.anyMatch(
                    a -> a.getFileName().toString().startsWith("economia-danificado-")));
        }
    }

    @Test
    public void arquivoPrincipalSumidoNaoViraMundoNovo() throws IOException {
        Persistencia p = comDados();
        p.economia().ajustar(ana, 500, "dono", "x");
        p.salvar();
        Files.delete(pasta().resolve("economia.json"));
        assertTrue(abrir(pasta()).economia().motivoDoBloqueio().isPresent());
    }

    @Test
    public void migrarDeixaSoOSaldoAntigo() throws IOException {
        Persistencia p = comDados();
        Economia e = p.economia();
        IdConta carla = IdConta.jogador(new UUID(1, 3));
        e.ajustar(ana, 5_000, "dono", "x");
        UUID compra = e.cobrar(new Cobranca(pedido("c1"), ana, 1_000, null, "Item")).id();
        UUID pendente = e.criarCobranca(new Cobranca(pedido("r1"), ana, 1, null, "x")).id();
        UUID aReceber = e.criarCobranca(new Cobranca(pedido("r2"), bia, 1, ana, "x")).id();
        e.registrarJogador(carla, "Ana_Nova");
        long circulando = e.indicadoresDeHoje().emCirculacao();

        assertTrue(e.migrar(ana, carla, "dono").sucesso());
        assertEquals(14_000, saldo(p, carla));
        assertFalse(e.saldo(ana).isPresent());
        assertEquals(circulando - 10_000, e.indicadoresDeHoje().emCirculacao());
        assertEquals(carla, e.procurarPorNome("Ana_Nova").orElseThrow());
        assertFalse(e.procurarPorNome("Ana").isPresent());
        assertEquals(SituacaoCobranca.CANCELADA,
                e.consultarCobranca("loja", pendente).orElseThrow().situacao());
        assertEquals(SituacaoCobranca.CANCELADA,
                e.consultarCobranca("loja", aReceber).orElseThrow().situacao());
        assertEquals(Resultado.CONTA_INEXISTENTE,
                e.ajustar(ana, 1, "dono", "x").resultado());

        // O extrato continua completo e soma exatamente o saldo.
        List<Movimento> extrato = e.historico(carla, 100);
        assertEquals(14_000, extrato.stream().mapToLong(Movimento::valor).sum());
        assertTrue(extrato.stream().anyMatch(m -> m.transacao().equals(compra)));
        assertTrue(extrato.stream().anyMatch(m -> m.tipo() == TipoMovimento.MIGRACAO));

        // Estorno de uma compra antiga chega na conta nova, também depois de reabrir.
        p.salvar();
        Persistencia depois = abrir(pasta());
        assertTrue(depois.economia()
                .estornar(new Estorno(pedido("e1"), compra, 1_000, "x")).sucesso());
        assertEquals(15_000, saldo(depois, carla));

        // Voltando ao nome antigo, o dinheiro volta sem gerar saldo novo.
        long antes = depois.economia().indicadoresDeHoje().emCirculacao();
        assertTrue(depois.economia().migrar(carla, ana, "dono").sucesso());
        assertEquals(15_000, saldo(depois, ana));
        assertEquals(antes, depois.economia().indicadoresDeHoje().emCirculacao());
        assertEquals(15_000, depois.economia().historico(ana, 100).stream()
                .mapToLong(Movimento::valor).sum());
        assertTrue(depois.economia().conferir());
    }

    @Test
    public void migrarNaoGeraDinheiroMesmoGastandoOSaldoInicial() throws IOException {
        Persistencia p = comDados();
        Economia e = p.economia();
        IdConta nova = IdConta.jogador(new UUID(1, 4));
        e.registrarJogador(nova, "Nova");
        // O nome novo manda o saldo inicial para um amigo antes da migração.
        e.ajustar(nova, -10_000, "dono", "x");
        assertTrue(e.migrar(ana, nova, "dono").sucesso());
        assertEquals(0, saldo(p, nova));
    }

    @Test
    public void jogadorDeTesteNaoTomaOLugarDoReal() throws IOException {
        Persistencia p = comDados();
        Economia e = p.economia();
        assertTrue(e.criarContaDeTeste("Teste1").sucesso());
        assertEquals(Resultado.PEDIDO_CONFLITANTE, e.criarContaDeTeste("teste1").resultado());
        assertEquals(Resultado.PEDIDO_CONFLITANTE, e.criarContaDeTeste("Ana").resultado());
        assertEquals(Resultado.PEDIDO_INVALIDO, e.criarContaDeTeste("a b").resultado());
        IdConta real = IdConta.jogador(new UUID(1, 5));
        e.registrarJogador(real, "Teste1");
        assertEquals(real, e.procurarPorNome("teste1").orElseThrow());
        p.salvar();
        assertEquals(real, abrir(pasta()).economia().procurarPorNome("teste1").orElseThrow());
    }

    @Test
    public void registrosAntigosSaoEsquecidosSemMudarSaldos() throws IOException {
        Persistencia p = comDados();
        Economia e = p.economia();
        Cobranca antiga = new Cobranca(pedido("velha"), ana, 100, null, "x");
        UUID idAntigo = e.cobrar(antiga).id();
        for (int i = 0; i < 260; i++) {
            e.ajustar(ana, 1, "dono", "x");
        }
        passarDias(Economia.DIAS_DE_RETENCAO);
        e.podar();
        // Dentro do prazo, a compra ainda pode ser estornada.
        assertTrue(e.estornar(new Estorno(pedido("e1"), idAntigo, 1, "x")).sucesso());
        passarDias(1);
        e.ajustar(ana, 1, "dono", "x");
        long antes = saldo(p, ana);
        p.salvar();
        assertEquals(antes, saldo(p, ana));
        assertEquals(Economia.MOVIMENTOS_POR_CONTA, e.historico(ana, 10_000).size());
        assertEquals(Resultado.NAO_ENCONTRADA,
                e.estornar(new Estorno(pedido("e2"), idAntigo, 1, "x")).resultado());
        assertTrue(abrir(pasta()).economia().conferir());
    }

    /** Um arquivo da versão 1 precisa abrir em todas as versões futuras do mod. */
    @Test
    public void abreArquivoDaVersaoUm() throws IOException {
        Files.createDirectories(pasta());
        try (var exemplo = getClass().getResourceAsStream("/economia-v1.json")) {
            assertNotNull("exemplo não encontrado", exemplo);
            Files.write(pasta().resolve("economia.json"), exemplo.readAllBytes());
        }
        Persistencia p = abrir(pasta());
        assertEquals("", p.economia().motivoDoBloqueio().orElse(""));
        assertEquals(9_500, saldo(p, ana));
        assertEquals("Ana", p.economia().nomeDe(ana).orElseThrow());
        assertEquals(2, p.economia().historico(ana, 10).size());
        Indicadores hoje = p.economia().indicadores(0);
        assertEquals(500, hoje.removido());
    }

    @Test
    public void notasSobrevivemAoReabrirEArquivoAdulteradoBloqueia() throws IOException {
        Persistencia p = comDados();
        var saque = p.economia().sacar(new Pedido("kscash", "s1"), ana, 2_000);
        assertTrue(saque.resposta().sucesso());
        p.salvar();
        assertTrue(Files.readString(pasta().resolve("economia.json")).contains("\"versao\":2"));

        Persistencia reaberta = abrir(pasta());
        assertEquals("", reaberta.economia().motivoDoBloqueio().orElse(""));
        assertEquals(2_000, reaberta.economia()
                .depositar(new Pedido("kscash", "d1"), bia, saque.notas()).total());

        // Aumentar as notas de uma série no arquivo não pode passar.
        String arquivo = Files.readString(pasta().resolve("economia.json"));
        assertTrue(arquivo.contains("\"de20\":1"));
        Files.writeString(pasta().resolve("economia.json"),
                arquivo.replace("\"de20\":1", "\"de20\":50"));
        assertTrue(abrir(pasta()).economia().motivoDoBloqueio().orElse("")
                .contains("notas em circulação"));
    }
}
