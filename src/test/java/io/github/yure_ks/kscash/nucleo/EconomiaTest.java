package io.github.yure_ks.kscash.nucleo;

import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.Credito;
import io.github.yure_ks.kscash.api.Estorno;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Indicadores;
import io.github.yure_ks.kscash.api.Movimento;
import io.github.yure_ks.kscash.api.Operacao;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resposta;
import io.github.yure_ks.kscash.api.Resultado;
import io.github.yure_ks.kscash.api.SituacaoCobranca;
import io.github.yure_ks.kscash.api.TipoMovimento;
import io.github.yure_ks.kscash.api.Transferencia;
import io.github.yure_ks.kscash.api.Venda;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class EconomiaTest {
    private long tick;
    private final Espiao vigia = new Espiao();
    private Economia economia;
    private final IdConta ana = IdConta.jogador(new UUID(1, 1));
    private final IdConta bia = IdConta.jogador(new UUID(1, 2));
    private final IdConta ninguem = IdConta.jogador(new UUID(9, 9));
    private int proximo;

    /** Anota os avisos e pode cancelar ou falhar de propósito. */
    private static final class Espiao implements Vigia {
        final List<Operacao> antes = new ArrayList<>();
        final List<Operacao> depois = new ArrayList<>();
        boolean cancelar;
        boolean falharDepois;
        Runnable durante;

        @Override
        public boolean permitir(Operacao operacao) {
            antes.add(operacao);
            if (durante != null) {
                Runnable acao = durante;
                durante = null;
                acao.run();
            }
            return !cancelar;
        }

        @Override
        public void concluida(Operacao operacao, UUID transacao) {
            depois.add(operacao);
            if (falharDepois) {
                throw new IllegalStateException("mod com defeito");
            }
        }
    }

    @Before
    public void preparar() {
        economia = new Economia(RegrasEconomia.padrao().comSaldoInicial(10_000), () -> tick, vigia);
        economia.abrirConta(ana);
        economia.abrirConta(bia);
        vigia.depois.clear();
    }

    private Pedido pedido() {
        return new Pedido("loja", "p" + proximo++);
    }

    private long saldo(IdConta conta) {
        return economia.saldo(conta).orElseThrow();
    }

    private Cobranca cobranca(long valor) {
        return new Cobranca(pedido(), ana, valor, null, "Compra");
    }

    private Transferencia transferencia(long valor) {
        return new Transferencia(pedido(), ana, bia, valor, "Presente");
    }

    private void passarDias(int dias) {
        tick += dias * Relogio.TICKS_POR_DIA;
    }

    @Test
    public void contaNovaComecaSemDinheiro() {
        Economia nova = new Economia(RegrasEconomia.padrao(), () -> 0, Vigia.NENHUM);
        IdConta conta = IdConta.jogador(UUID.randomUUID());
        assertTrue(nova.abrirConta(conta));
        assertEquals(0, nova.saldo(conta).orElse(-1));
        assertTrue(nova.historico(conta, 10).isEmpty());
        assertEquals(0, nova.indicadoresDeHoje().emCirculacao());
        assertTrue(nova.conferir());
    }

    @Test
    public void avisaUmaVezQuandoACobrancaEhCriada() {
        java.util.List<Cobranca> avisadas = new java.util.ArrayList<>();
        Economia propria = new Economia(RegrasEconomia.padrao().comSaldoInicial(10_000), () -> 0, new Vigia() {
            @Override
            public void cobrancaCriada(Cobranca cobranca) {
                avisadas.add(cobranca);
            }
        });
        IdConta pagador = IdConta.jogador(new java.util.UUID(9, 9));
        propria.abrirConta(pagador);
        Cobranca cobranca = new Cobranca(new Pedido("loja", "c-1"), pagador, 500, null, "Aluguel");
        assertTrue(propria.criarCobranca(cobranca).sucesso());
        assertTrue(propria.criarCobranca(cobranca).sucesso());
        assertEquals(1, avisadas.size());
    }

    @Test
    public void listaSoContasQueValemEmOrdemAlfabetica() {
        IdConta velha = IdConta.jogador(new UUID(2, 1));
        IdConta nova = IdConta.jogador(new UUID(2, 2));
        economia.registrarJogador(ana, "carla");
        economia.registrarJogador(bia, "Bruno");
        economia.registrarJogador(velha, "Antigo");
        economia.registrarJogador(nova, "Davi");
        economia.criarContaDeTeste("Amigo");
        economia.migrar(velha, nova, "admin");

        assertEquals(List.of("Amigo", "Bruno", "carla", "Davi"),
                economia.contasAtivas().stream().map(ContaNomeada::nome).toList());
        assertTrue(economia.contasAtivas().get(0).teste());
        assertFalse(economia.contasAtivas().get(1).teste());
    }

    @Test
    public void cobrancaInformaODiaEmQueVence() {
        passarDias(2);
        Resposta criada = economia.criarCobranca(new Cobranca(pedido(), ana, 100, null, "x"));
        assertEquals(2 + RegrasEconomia.padrao().validadeCobrancaEmDias(),
                economia.venceNoDia(criada.id()).getAsLong());
        assertTrue(economia.venceNoDia(UUID.randomUUID()).isEmpty());
    }

    @Test
    public void contaNovaRecebeSaldoInicialUmaVezSo() {
        assertEquals(10_000, saldo(ana));
        assertFalse(economia.abrirConta(ana));
        assertEquals(10_000, saldo(ana));
        Indicadores hoje = economia.indicadoresDeHoje();
        assertEquals(20_000, hoje.saldoInicial());
        assertEquals(0, hoje.criado());
        assertEquals(20_000, hoje.emCirculacao());
        assertFalse(economia.saldo(ninguem).isPresent());
        assertThrows(IllegalArgumentException.class, () -> economia.abrirConta(IdConta.NOTAS));
    }

    @Test
    public void cobrancaDoSistemaTiraDinheiroDeCirculacao() {
        Resposta resposta = economia.cobrar(cobranca(2_500));
        assertTrue(resposta.sucesso());
        assertEquals(7_500, saldo(ana));
        assertEquals(2_500, economia.indicadoresDeHoje().removido());
        assertEquals(17_500, economia.indicadoresDeHoje().emCirculacao());
        Movimento ultimo = economia.historico(ana, 10).get(0);
        assertEquals(-2_500, ultimo.valor());
        assertEquals(TipoMovimento.COBRANCA, ultimo.tipo());
        assertEquals("loja", ultimo.autor());
    }

    @Test
    public void cobrancaComRecebedorEntregaODinheiro() {
        assertTrue(economia.cobrar(new Cobranca(pedido(), ana, 300, bia, "Item")).sucesso());
        assertEquals(9_700, saldo(ana));
        assertEquals(10_300, saldo(bia));
        assertEquals(0, economia.indicadoresDeHoje().removido());
        assertEquals(ana, economia.historico(bia, 1).get(0).contraparte());
    }

    @Test
    public void semSaldoNadaSeMove() {
        Resposta resposta = economia.transferir(transferencia(10_001));
        assertEquals(Resultado.SALDO_INSUFICIENTE, resposta.resultado());
        assertEquals(10_000, saldo(ana));
        assertEquals(10_000, saldo(bia));
        assertEquals(1, economia.historico(ana, 10).size());
        assertTrue(vigia.depois.isEmpty());
        assertTrue(economia.transferir(transferencia(10_000)).sucesso());
        assertEquals(0, saldo(ana));
    }

    @Test
    public void pedidoRepetidoNaoCobraDuasVezes() {
        Cobranca compra = cobranca(1_000);
        Resposta primeira = economia.cobrar(compra);
        Resposta segunda = economia.cobrar(compra);
        assertEquals(primeira, segunda);
        assertEquals(9_000, saldo(ana));
        assertEquals(1, vigia.depois.size());

        Cobranca adulterada = new Cobranca(compra.pedido(), ana, 2_000, null, "Compra");
        assertEquals(Resultado.PEDIDO_CONFLITANTE, economia.cobrar(adulterada).resultado());
        assertEquals(Resultado.PEDIDO_CONFLITANTE,
                economia.criarCobranca(compra).resultado());
        assertEquals(9_000, saldo(ana));

        // O mesmo código em outro mod é outro pedido.
        Cobranca outroMod = new Cobranca(new Pedido("frota", compra.pedido().idPedido()),
                ana, 1_000, null, "Compra");
        assertTrue(economia.cobrar(outroMod).sucesso());
        assertEquals(8_000, saldo(ana));
    }

    @Test
    public void respostaDeFalhaTambemERepetida() {
        Transferencia grande = transferencia(15_000);
        assertEquals(Resultado.SALDO_INSUFICIENTE, economia.transferir(grande).resultado());
        economia.ajustar(ana, 10_000, "dono", "ajuda");
        assertEquals(Resultado.SALDO_INSUFICIENTE, economia.transferir(grande).resultado());
        assertEquals(20_000, saldo(ana));
    }

    @Test
    public void pedidosInvalidosSaoRecusados() {
        for (long valor : new long[]{0, -1, Long.MIN_VALUE, Long.MAX_VALUE}) {
            assertEquals(Resultado.VALOR_INVALIDO, economia.cobrar(cobranca(valor)).resultado());
            assertEquals(Resultado.VALOR_INVALIDO,
                    economia.transferir(transferencia(valor)).resultado());
        }
        Resultado invalido = Resultado.PEDIDO_INVALIDO;
        assertEquals(invalido, economia.cobrar(null).resultado());
        assertEquals(invalido, economia.transferir(
                new Transferencia(pedido(), ana, ana, 1, "x")).resultado());
        assertEquals(invalido, economia.transferir(
                new Transferencia(pedido(), IdConta.EMISSAO, ana, 1, "x")).resultado());
        assertEquals(invalido, economia.cobrar(
                new Cobranca(pedido(), ana, 1, IdConta.NOTAS, "x")).resultado());
        assertEquals(invalido, economia.cobrar(
                new Cobranca(pedido(), ana, 1, ana, "x")).resultado());
        assertEquals(invalido, economia.cobrar(
                new Cobranca(pedido(), ana, 1, null, " ")).resultado());
        assertEquals(invalido, economia.cobrar(
                new Cobranca(new Pedido("admin:x", "1"), ana, 1, null, "x")).resultado());
        assertEquals(invalido, economia.cobrar(
                new Cobranca(new Pedido("loja", ""), ana, 1, null, "x")).resultado());
        assertEquals(Resultado.CONTA_INEXISTENTE, economia.transferir(
                new Transferencia(pedido(), ana, ninguem, 1, "x")).resultado());
        assertEquals(Resultado.CONTA_INEXISTENTE, economia.cobrar(
                new Cobranca(pedido(), ninguem, 1, null, "x")).resultado());
        assertEquals(10_000, saldo(ana));
    }

    @Test
    public void creditoTemLimiteDiarioPorMod() {
        assertTrue(economia.creditar(new Credito(pedido(), ana, 900_000, "Salário")).sucesso());
        assertEquals(Resultado.LIMITE_EXCEDIDO,
                economia.creditar(new Credito(pedido(), bia, 100_001, "Salário")).resultado());
        assertTrue(economia.creditar(new Credito(pedido(), bia, 100_000, "Salário")).sucesso());
        Credito outroMod = new Credito(new Pedido("missoes", "1"), ana, 1_000_000, "Prêmio");
        assertTrue(economia.creditar(outroMod).sucesso());
        assertEquals(2_000_000, economia.indicadoresDeHoje().criado());

        passarDias(1);
        assertTrue(economia.creditar(new Credito(pedido(), ana, 1_000_000, "Salário")).sucesso());
        assertEquals(1_000_000, economia.indicadoresDeHoje().criado());
    }

    @Test
    public void estornoDevolveNoMaximoOValorCobrado() {
        UUID compra = economia.cobrar(cobranca(5_000)).id();
        assertTrue(economia.estornar(new Estorno(pedido(), compra, 2_000, "Faltou")).sucesso());
        assertEquals(Resultado.LIMITE_EXCEDIDO,
                economia.estornar(new Estorno(pedido(), compra, 3_001, "Faltou")).resultado());
        Estorno resto = new Estorno(pedido(), compra, 3_000, "Faltou");
        assertTrue(economia.estornar(resto).sucesso());
        assertTrue(economia.estornar(resto).sucesso());
        assertEquals(10_000, saldo(ana));
        assertEquals(0, economia.indicadoresDeHoje().removido());
        assertEquals(Resultado.LIMITE_EXCEDIDO,
                economia.estornar(new Estorno(pedido(), compra, 1, "De novo")).resultado());
    }

    @Test
    public void estornoSoDoProprioModESoDeCobranca() {
        UUID compra = economia.cobrar(cobranca(5_000)).id();
        Estorno intruso = new Estorno(new Pedido("frota", "1"), compra, 1, "x");
        assertEquals(Resultado.SEM_PERMISSAO, economia.estornar(intruso).resultado());
        UUID envio = economia.transferir(transferencia(100)).id();
        assertEquals(Resultado.NAO_ENCONTRADA,
                economia.estornar(new Estorno(pedido(), envio, 1, "x")).resultado());
        assertEquals(Resultado.NAO_ENCONTRADA,
                economia.estornar(new Estorno(pedido(), UUID.randomUUID(), 1, "x")).resultado());
    }

    @Test
    public void estornoExigeSaldoDeQuemRecebeu() {
        UUID compra = economia.cobrar(new Cobranca(pedido(), ana, 1_000, bia, "Item")).id();
        economia.ajustar(bia, -11_000, "dono", "gastou tudo");
        assertEquals(Resultado.SALDO_INSUFICIENTE,
                economia.estornar(new Estorno(pedido(), compra, 1_000, "x")).resultado());
        assertEquals(9_000, saldo(ana));
    }

    @Test
    public void cobrancaADistanciaSoDebitaQuandoAprovada() {
        Cobranca conta = cobranca(4_000);
        UUID id = economia.criarCobranca(conta).id();
        assertEquals(id, economia.criarCobranca(conta).id());
        assertEquals(10_000, saldo(ana));
        assertEquals(1, economia.cobrancasPendentes(ana).size());
        assertEquals(Resultado.SEM_PERMISSAO, economia.aprovarCobranca(bia, id).resultado());
        assertFalse(economia.consultarCobranca("frota", id).isPresent());

        Resposta paga = economia.aprovarCobranca(ana, id);
        assertTrue(paga.sucesso());
        assertEquals(paga, economia.aprovarCobranca(ana, id));
        assertEquals(6_000, saldo(ana));
        assertEquals(1, vigia.depois.size());
        assertEquals(SituacaoCobranca.PAGA,
                economia.consultarCobranca("loja", id).orElseThrow().situacao());
        assertEquals(paga.id(),
                economia.consultarCobranca("loja", id).orElseThrow().transacao());
        assertEquals(Resultado.NAO_ENCONTRADA,
                economia.cancelarCobranca("loja", id).resultado());
        assertTrue(economia.estornar(new Estorno(pedido(), paga.id(), 4_000, "x")).sucesso());
    }

    @Test
    public void cobrancaSemSaldoContinuaPendente() {
        UUID id = economia.criarCobranca(cobranca(12_000)).id();
        assertEquals(Resultado.SALDO_INSUFICIENTE, economia.aprovarCobranca(ana, id).resultado());
        economia.ajustar(ana, 2_000, "dono", "ajuda");
        assertTrue(economia.aprovarCobranca(ana, id).sucesso());
        assertEquals(0, saldo(ana));
    }

    @Test
    public void cobrancaRecusadaCanceladaOuVencidaNaoPodeSerPaga() {
        UUID recusada = economia.criarCobranca(cobranca(1)).id();
        UUID cancelada = economia.criarCobranca(cobranca(1)).id();
        UUID vencida = economia.criarCobranca(cobranca(1)).id();
        assertTrue(economia.recusarCobranca(ana, recusada).sucesso());
        assertEquals(Resultado.SEM_PERMISSAO,
                economia.cancelarCobranca("frota", cancelada).resultado());
        assertTrue(economia.cancelarCobranca("loja", cancelada).sucesso());
        assertTrue(economia.cancelarCobranca("loja", cancelada).sucesso());
        passarDias(7);
        for (UUID id : List.of(recusada, cancelada, vencida)) {
            assertEquals(Resultado.NAO_ENCONTRADA, economia.aprovarCobranca(ana, id).resultado());
        }
        assertEquals(SituacaoCobranca.EXPIRADA,
                economia.consultarCobranca("loja", vencida).orElseThrow().situacao());
        assertEquals(10_000, saldo(ana));
    }

    @Test
    public void haLimiteDeCobrancasPendentes() {
        for (int i = 0; i < 20; i++) {
            assertTrue(economia.criarCobranca(cobranca(1)).sucesso());
        }
        assertEquals(Resultado.LIMITE_EXCEDIDO,
                economia.criarCobranca(cobranca(1)).resultado());
    }

    @Test
    public void vendaSoContaNoConsumo() {
        Venda venda = new Venda(pedido(), ana, null, 700, "comida");
        assertTrue(economia.registrarVenda(venda).sucesso());
        assertTrue(economia.registrarVenda(venda).sucesso());
        assertEquals(700, economia.indicadoresDeHoje().vendas());
        assertEquals(10_000, saldo(ana));
    }

    @Test
    public void avisoAnteriorPodeCancelar() {
        vigia.cancelar = true;
        assertEquals(Resultado.CANCELADA, economia.cobrar(cobranca(10)).resultado());
        UUID id = economia.criarCobranca(cobranca(10)).id();
        assertEquals(Resultado.CANCELADA, economia.aprovarCobranca(ana, id).resultado());
        assertEquals(10_000, saldo(ana));
        assertTrue(vigia.depois.isEmpty());
        vigia.cancelar = false;
        assertTrue(economia.aprovarCobranca(ana, id).sucesso());
    }

    @Test
    public void modComDefeitoNoAvisoNaoQuebraAOperacao() {
        vigia.falharDepois = true;
        assertTrue(economia.cobrar(cobranca(10)).sucesso());
        assertEquals(9_990, saldo(ana));
        vigia.durante = () -> {
            throw new IllegalStateException("mod com defeito");
        };
        assertThrows(IllegalStateException.class, () -> economia.cobrar(cobranca(10)));
        assertEquals(9_990, saldo(ana));
    }

    @Test
    public void sabeSeUmPedidoJaFoiAtendido() {
        Pedido pedido = new Pedido("loja", "consulta");
        assertFalse(economia.pedidoAtendido(pedido));
        economia.cobrar(new Cobranca(pedido, ana, 100, null, "Compra"));
        assertTrue(economia.pedidoAtendido(pedido));
    }

    @Test
    public void repetirOPedidoDentroDoAvisoNaoDuplica() {
        Cobranca compra = cobranca(1_000);
        vigia.durante = () -> assertTrue(economia.cobrar(compra).sucesso());
        assertTrue(economia.cobrar(compra).sucesso());
        assertEquals(9_000, saldo(ana));
        assertEquals(1, vigia.depois.size());
    }

    @Test
    public void gastarDentroDoAvisoNaoDeixaSaldoNegativo() {
        vigia.durante = () -> assertTrue(economia.cobrar(cobranca(8_000)).sucesso());
        assertEquals(Resultado.SALDO_INSUFICIENTE,
                economia.cobrar(cobranca(8_000)).resultado());
        assertEquals(2_000, saldo(ana));
    }

    @Test
    public void administradorAcrescentaERetira() {
        assertTrue(economia.ajustar(ana, 500, "dono", "prêmio").sucesso());
        assertTrue(economia.ajustar(ana, -1_000, "dono", "multa").sucesso());
        assertEquals(Resultado.SALDO_INSUFICIENTE,
                economia.ajustar(ana, -100_000, "dono", "multa").resultado());
        assertEquals(9_500, saldo(ana));
        assertEquals("admin:dono", economia.historico(ana, 1).get(0).autor());
        assertEquals(500, economia.indicadoresDeHoje().criado());
        assertEquals(1_000, economia.indicadoresDeHoje().removido());
    }

    @Test
    public void contasQueNaoFechamBloqueiamTudo() {
        assertTrue(economia.conferir());
        economia.livro().restaurarSaldo(ana, 999_999);
        assertFalse(economia.conferir());
        assertEquals(Resultado.BLOQUEADO, economia.cobrar(cobranca(1)).resultado());
        assertEquals(Resultado.BLOQUEADO, economia.transferir(transferencia(1)).resultado());
        assertEquals(Resultado.BLOQUEADO, economia.ajustar(ana, 1, "dono", "x").resultado());
        assertFalse(economia.abrirConta(ninguem));
        assertEquals(999_999, saldo(ana));
    }

    @Test
    public void muitasOperacoesAoMesmoTempo() throws InterruptedException {
        Economia paralela = new Economia(RegrasEconomia.padrao().comSaldoInicial(10_000), () -> 0, Vigia.NENHUM);
        List<IdConta> contas = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            contas.add(IdConta.jogador(new UUID(2, i)));
            paralela.abrirConta(contas.get(i));
        }
        Cobranca repetida = new Cobranca(new Pedido("loja", "unica"), contas.get(0), 1,
                contas.get(1), "x");
        AtomicInteger erros = new AtomicInteger();
        List<Thread> threads = new ArrayList<>();
        for (int n = 0; n < 8; n++) {
            int semente = n;
            threads.add(new Thread(() -> {
                Random sorte = new Random(semente);
                for (int i = 0; i < 2_000; i++) {
                    int de = sorte.nextInt(4);
                    int para = (de + 1 + sorte.nextInt(3)) % 4;
                    paralela.transferir(new Transferencia(new Pedido("t" + semente, "i" + i),
                            contas.get(de), contas.get(para), 1 + sorte.nextInt(5_000), "x"));
                    if (!paralela.cobrar(repetida).sucesso()
                            && !paralela.cobrar(repetida).resultado()
                            .equals(Resultado.SALDO_INSUFICIENTE)) {
                        erros.incrementAndGet();
                    }
                }
            }));
        }
        threads.forEach(Thread::start);
        for (Thread thread : threads) {
            thread.join();
        }
        assertEquals(0, erros.get());
        assertTrue(paralela.conferir());
        long total = contas.stream().mapToLong(c -> paralela.saldo(c).orElseThrow()).sum();
        assertEquals(40_000, total);
        long vezes = paralela.historico(contas.get(0), Integer.MAX_VALUE).stream()
                .filter(m -> m.tipo() == TipoMovimento.COBRANCA).count();
        assertTrue("pedido repetido executado " + vezes + " vezes", vezes <= 1);
    }

    @Test
    public void sorteioDeOperacoesNuncaCriaNemSomeDinheiro() {
        Random sorte = new Random(42);
        List<IdConta> contas = List.of(ana, bia, ninguem);
        List<UUID> compras = new ArrayList<>();
        List<UUID> pendentes = new ArrayList<>();
        for (int i = 0; i < 5_000; i++) {
            IdConta de = contas.get(sorte.nextInt(3));
            IdConta para = contas.get(sorte.nextInt(3));
            long valor = sorte.nextInt(30_000) - 500;
            switch (sorte.nextInt(9)) {
                case 0 -> economia.transferir(
                        new Transferencia(pedido(), de, para, valor, "x"));
                case 1 -> {
                    Resposta r = economia.cobrar(new Cobranca(pedido(), de, valor,
                            sorte.nextBoolean() ? para : null, "x"));
                    if (r.sucesso()) {
                        compras.add(r.id());
                    }
                }
                case 2 -> economia.creditar(new Credito(pedido(), de, valor, "x"));
                case 3 -> economia.ajustar(de, valor - 15_000, "dono", "x");
                case 4 -> {
                    if (!compras.isEmpty()) {
                        economia.estornar(new Estorno(pedido(),
                                compras.get(sorte.nextInt(compras.size())), valor, "x"));
                    }
                }
                case 5 -> {
                    Resposta r = economia.criarCobranca(
                            new Cobranca(pedido(), de, valor, null, "x"));
                    if (r.sucesso()) {
                        pendentes.add(r.id());
                    }
                }
                case 6 -> {
                    if (!pendentes.isEmpty()) {
                        Resposta r = economia.aprovarCobranca(de,
                                pendentes.get(sorte.nextInt(pendentes.size())));
                        if (r.sucesso()) {
                            compras.add(r.id());
                        }
                    }
                }
                case 7 -> economia.abrirConta(de);
                default -> passarDias(sorte.nextInt(2));
            }
            assertTrue(economia.conferir());
        }
        long emContas = contas.stream().mapToLong(c -> economia.saldo(c).orElse(0)).sum();
        long pelosDias = 0;
        for (long dia = 0; dia <= tick / Relogio.TICKS_POR_DIA; dia++) {
            Indicadores d = economia.indicadores(dia);
            pelosDias += d.saldoInicial() + d.criado() - d.removido();
        }
        assertEquals(emContas, pelosDias);
        assertEquals(emContas, economia.indicadoresDeHoje().emCirculacao());
    }
}
